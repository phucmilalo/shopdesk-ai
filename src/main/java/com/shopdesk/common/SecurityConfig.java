package com.shopdesk.common;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    public static final String ROLE_CLAIM = "role";

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) throws Exception {
        var bearerEntryPoint = new BearerTokenAuthenticationEntryPoint();
        return http
                // API dùng header Authorization nên trang khác không giả request được.
                // Cookie refresh có SameSite=Strict, xem AuthController.
                .csrf(csrf -> csrf.disable())
                // Trình duyệt chỉ chạy script từ chính trang này, nên lỡ có chỗ chèn được mã thì mã đó cũng không chạy
                .headers(headers -> headers.contentSecurityPolicy(csp -> csp.policyDirectives(
                        "default-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; object-src 'none'; base-uri 'self'")))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(HttpMethod.POST, "/api/auth/*").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/google").permitAll()
                        // Khách không có tài khoản; từng API tự kiểm tra mã khách
                        .requestMatchers("/api/public/**").permitAll()
                        // Quyền nghe từng kênh được kiểm tra trong module realtime
                        .requestMatchers("/ws").permitAll()
                        .requestMatchers("/actuator/health").permitAll()
                        // Chỉ là giao diện; dữ liệu trong đó lấy qua API có kiểm tra quyền
                        .requestMatchers("/", "/index.html", "/login.html", "/chat.html", "/js/**", "/css/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        // Chỉ là tài liệu mô tả; gọi API trong đó vẫn cần token
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        // API mới mặc định phải đăng nhập, quên khai báo cũng không bị hở
                        .anyRequest().authenticated())
                .oauth2ResourceServer(server -> server
                        .jwt(Customizer.withDefaults())
                        // Lỗi 401 xảy ra ở filter, trước controller, nên phải tự chuyển sang GlobalExceptionHandler.
                        // bearerEntryPoint chỉ thêm header WWW-Authenticate, không ghi body.
                        .authenticationEntryPoint((request, response, ex) -> {
                            bearerEntryPoint.commence(request, response, ex);
                            exceptionResolver.resolveException(request, response, null, ex);
                        }))
                .build();
    }

    /** Đổi claim role "OWNER" thành quyền "ROLE_OWNER" để dùng được hasRole('OWNER'). */
    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        var authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName(ROLE_CLAIM);
        authorities.setAuthorityPrefix("ROLE_");
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
