package com.shopdesk.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.util.StringUtils;

/** Chưa có Client ID thì cả phần này không tồn tại, ứng dụng vẫn chạy bằng email và mật khẩu. */
@Configuration(proxyBeanMethods = false)
@Conditional(GoogleLoginConfig.Configured.class)
class GoogleLoginConfig {

    static final String REGISTRATION_ID = "google";
    private static final String CLIENT_ID = "shopdesk.auth.google.client-id";
    private static final String CLIENT_SECRET = "shopdesk.auth.google.client-secret";

    /** Không dùng cấu hình có sẵn của Spring Boot, vì nó không cho khởi động khi Client ID để trống. */
    static class Configured implements Condition {

        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            Environment environment = context.getEnvironment();
            return StringUtils.hasText(environment.getProperty(CLIENT_ID))
                    && StringUtils.hasText(environment.getProperty(CLIENT_SECRET));
        }
    }

    @Bean
    ClientRegistrationRepository clientRegistrations(Environment environment) {
        return new InMemoryClientRegistrationRepository(CommonOAuth2Provider.GOOGLE.getBuilder(REGISTRATION_ID)
                .clientId(environment.getRequiredProperty(CLIENT_ID))
                .clientSecret(environment.getRequiredProperty(CLIENT_SECRET))
                // Mặc định địa chỉ này đổi theo nơi gọi, mà Google chỉ chấp nhận đúng địa chỉ đã khai báo
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .scope("openid") // chỉ cần biết là ai, không xin email hay tên
                .userInfoUri(null) // mã tài khoản đã có trong ID token, khỏi gọi Google thêm một lần
                .build());
    }

    @Bean
    OAuth2AuthorizationRequestResolver googleRequests(ClientRegistrationRepository registrations) {
        var resolver = new DefaultOAuth2AuthorizationRequestResolver(registrations);
        // Luôn cho chọn tài khoản, nếu không thì máy dùng chung sẽ lấy luôn tài khoản Google đang mở
        resolver.setAuthorizationRequestCustomizer(request ->
                request.additionalParameters(parameters -> parameters.put("prompt", "select_account")));
        return resolver;
    }

    /** Chỉ nhận hai địa chỉ của Google; mọi địa chỉ khác vẫn đi qua SecurityConfig. */
    @Bean
    @Order(1)
    SecurityFilterChain googleLoginFilterChain(
            HttpSecurity http, OAuth2AuthorizationRequestResolver requests, GoogleLogin google) throws Exception {
        return http
                .securityMatcher("/oauth2/authorization/" + REGISTRATION_ID, "/login/oauth2/code/" + REGISTRATION_ID)
                .csrf(csrf -> csrf.disable()) // state đã chặn việc trang khác giả lần quay về
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize.anyRequest().denyAll())
                .oauth2Login(login -> login
                        .loginPage("/login.html")
                        .authorizationEndpoint(endpoint -> endpoint.authorizationRequestResolver(requests))
                        // Mặc định Spring giữ token của Google trong bộ nhớ mãi. Để trong phiên thì mất cùng phiên.
                        .authorizedClientRepository(new HttpSessionOAuth2AuthorizedClientRepository())
                        .successHandler(google::onSuccess)
                        .failureHandler(google::onFailure))
                .build();
    }
}
