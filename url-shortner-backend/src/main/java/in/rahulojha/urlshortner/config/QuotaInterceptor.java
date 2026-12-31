package in.rahulojha.urlshortner.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.util.Assert;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.List;

/**
 * Charges POST attempts before body validation using the immediate peer address.
 * Each scope has its own Redis window. Redis access failures allow the request through.
 */
@Slf4j
final class QuotaInterceptor implements HandlerInterceptor {
    // Start a fixed window on the first attempt. Rejections never extend its TTL.
    private static final RedisScript<Long> RETRY_AFTER = RedisScript.of("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then redis.call('EXPIRE', KEYS[1], ARGV[2]) end
            if count <= tonumber(ARGV[1]) then return 0 end
            return math.max(1, math.ceil(redis.call('PTTL', KEYS[1]) / 1000))
            """, Long.class);

    private final StringRedisTemplate redis;
    private final String scope;
    private final String limit;
    private final String seconds;
    private final boolean anonymousOnly;

    QuotaInterceptor(StringRedisTemplate redis, String scope, int limit, int seconds, boolean anonymousOnly) {
        Assert.isTrue(limit > 0 && seconds > 0, scope + " quota and window must be positive");
        this.redis = redis;
        this.scope = scope;
        this.limit = Integer.toString(limit);
        this.seconds = Integer.toString(seconds);
        this.anonymousOnly = anonymousOnly;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!"POST".equals(request.getMethod()) || (anonymousOnly && request.getUserPrincipal() != null)) {
            return true;
        }
        Long retryAfter;
        try {
            String key = "quota:" + scope + ":" + request.getRemoteAddr();
            retryAfter = redis.execute(RETRY_AFTER, List.of(key), limit, seconds);
        } catch (DataAccessException unavailable) {
            log.warn("{} quota unavailable, allowing request ({})", scope, unavailable.getClass().getSimpleName());
            return true;
        }
        if (retryAfter == null || retryAfter == 0) {
            return true;
        }
        response.setHeader(HttpHeaders.RETRY_AFTER, retryAfter.toString());
        throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
    }
}
