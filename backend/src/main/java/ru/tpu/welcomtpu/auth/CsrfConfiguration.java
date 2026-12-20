package ru.tpu.welcomtpu.auth;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "security.csrf.enabled", havingValue = "true", matchIfMissing = true)
public class CsrfConfiguration {

    @Bean
    FilterRegistrationBean<CsrfFilter> csrfFilter() {
        var registration = new FilterRegistrationBean<>(
                new CsrfFilter(new HttpSessionCsrfTokenRepository()));
        registration.addUrlPatterns("/api/v1/admin/*", "/api/v1/auth/logout", "/api/v1/auth/csrf");
        registration.setOrder(AdminAuthFilter.ORDER + 1);
        return registration;
    }
}
