package in.rahulojha.urlshortner.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
@RequiredArgsConstructor
public class CreationQuotaConfig implements WebMvcConfigurer {
    private final CreationQuotaInterceptor quota;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(quota).addPathPatterns("/api/shorten");
    }
}
