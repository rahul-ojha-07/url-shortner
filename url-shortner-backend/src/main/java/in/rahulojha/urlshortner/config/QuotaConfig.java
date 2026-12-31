package in.rahulojha.urlshortner.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
public class QuotaConfig implements WebMvcConfigurer {
    private final QuotaInterceptor shorten;
    private final QuotaInterceptor login;
    private final QuotaInterceptor register;

    public QuotaConfig(StringRedisTemplate redis,
                       @Value("${app.quota.limit:10}") int shortenLimit,
                       @Value("${app.quota.seconds:60}") int shortenSeconds,
                       @Value("${app.quota.login.limit:10}") int loginLimit,
                       @Value("${app.quota.login.seconds:60}") int loginSeconds,
                       @Value("${app.quota.register.limit:5}") int registerLimit,
                       @Value("${app.quota.register.seconds:600}") int registerSeconds) {
        shorten = new QuotaInterceptor(redis, "shorten", shortenLimit, shortenSeconds, true);
        login = new QuotaInterceptor(redis, "login", loginLimit, loginSeconds, false);
        register = new QuotaInterceptor(redis, "register", registerLimit, registerSeconds, false);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(shorten).addPathPatterns("/api/shorten");
        registry.addInterceptor(login).addPathPatterns("/api/auth/authenticate");
        registry.addInterceptor(register).addPathPatterns("/api/auth/register");
    }
}
