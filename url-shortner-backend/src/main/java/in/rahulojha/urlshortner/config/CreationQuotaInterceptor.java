package in.rahulojha.urlshortner.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.List;

@Slf4j
@Component
public class CreationQuotaInterceptor implements HandlerInterceptor {
    // Start a fixed window on the first attempt. Rejections never extend its TTL.
    private static final RedisScript<Long> RETRY_AFTER = RedisScript.of("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then redis.call('EXPIRE', KEYS[1], ARGV[2]) end
            if count <= tonumber(ARGV[1]) then return 0 end
            return math.max(1, math.ceil(redis.call('PTTL', KEYS[1]) / 1000))
            """, Long.class);

    private final StringRedisTemplate redis;
    private final String limit;
    private final String seconds;

    public CreationQuotaInterceptor(StringRedisTemplate redis,
                                    @Value("${app.quota.limit:10}") int limit,
                                    @Value("${app.quota.seconds:60}") int seconds) {
        Assert.isTrue(limit > 0 && seconds > 0, "Creation quota and window must be positive");
        this.redis = redis;
        this.limit = Integer.toString(limit);
        this.seconds = Integer.toString(seconds);
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!"POST".equals(request.getMethod()) || request.getUserPrincipal() != null) {
            return true;
        }
        Long retryAfter;
        try {
            String key = "quota:shorten:" + request.getRemoteAddr();
            retryAfter = redis.execute(RETRY_AFTER, List.of(key), limit, seconds);
        } catch (DataAccessException unavailable) {
            log.warn("Anonymous creation quota unavailable, allowing request ({})",
                    unavailable.getClass().getSimpleName());
            return true;
        }
        if (retryAfter == null || retryAfter == 0) {
            return true;
        }
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader(HttpHeaders.RETRY_AFTER, retryAfter.toString());
        return false;
    }
}
