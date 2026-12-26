package com.shopdesk.realtime;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration
@EnableWebSocketMessageBroker
class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final StompAccessInterceptor accessInterceptor;

    WebSocketConfig(StompAccessInterceptor accessInterceptor) {
        this.accessInterceptor = accessInterceptor;
    }

    /** Mặc định chỉ nhận kết nối từ trang cùng tên miền. */
    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws");
    }

    // shortcut: broker nằm trong bộ nhớ nên chỉ chạy được một máy chủ, cần broker ngoài khi chạy nhiều máy
    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic");
        // Không có dòng này thì hai tin gửi sát nhau có thể tới sai thứ tự
        registry.setPreservePublishOrder(true);
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(accessInterceptor);
    }
}
