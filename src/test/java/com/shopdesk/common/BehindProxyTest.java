package com.shopdesk.common;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.concurrent.TimeUnit;

import com.shopdesk.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Cấu hình của bản online, xem README: proxy nhận HTTPS rồi gọi ứng dụng bằng HTTP và ghi đè X-Real-IP, X-Forwarded-*.
 * Ở đây test đóng vai proxy, vì kết nối từ chính máy này cũng được Tomcat tin.
 */
@IntegrationTest
@TestPropertySource(properties = {
        "server.request.header.forwarded.strategy=web-server",
        "server.tomcat.remoteip.remote-ip-header=X-Real-IP"
})
class BehindProxyTest {

    @LocalServerPort
    int port;

    @Test
    void limitsFollowTheVisitorAddressAndCannotBeEvaded() throws Exception {
        for (int i = 0; i < 10; i++) {
            assertThat(wrongLogin("203.0.113.1", "198.51.100." + i)).isEqualTo(401);
        }

        assertThat(wrongLogin("203.0.113.1", "198.51.100.99")).isEqualTo(429);
        assertThat(wrongLogin("203.0.113.2", "203.0.113.1")).isEqualTo(401);
    }

    @Test
    void webSocketAcceptsOnlyTheHttpsPageOfThisSite() throws Exception {
        connect("https://shop.example");

        assertThatThrownBy(() -> connect("https://trang-khac.example")).hasStackTraceContaining("403");
    }

    private int wrongLogin(String realIp, String forgedForwardedFor) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/login"))
                .header("Content-Type", "application/json")
                .header("X-Real-IP", realIp)
                .header("X-Forwarded-For", forgedForwardedFor)
                .POST(BodyPublishers.ofString("""
                        {"email": "khong-co@example.com", "password": "sai-mat-khau"}
                        """))
                .build();
        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(request, BodyHandlers.discarding()).statusCode();
        }
    }

    private void connect(String origin) throws Exception {
        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        headers.setOrigin(origin);
        headers.set("X-Forwarded-Proto", "https");
        headers.set("X-Forwarded-Host", "shop.example");
        new StandardWebSocketClient()
                .execute(new AbstractWebSocketHandler() { }, headers, URI.create("ws://localhost:" + port + "/ws"))
                .get(5, TimeUnit.SECONDS).close();
    }
}
