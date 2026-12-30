package com.shopdesk.auth;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.util.Assert;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Thay cho Google: phát mã, đổi mã lấy ID token có chữ ký thật và kiểm tra PKCE như Google.
 * Chỉ đổi địa chỉ máy chủ trong cấu hình của ứng dụng, phần còn lại giữ nguyên để được test.
 */
@TestComponent
class FakeGoogle implements BeanPostProcessor, DisposableBean {

    static final String CLIENT_ID = "client-id-gia";
    static final String CLIENT_SECRET = "client-secret-gia";
    private static final String ISSUER = "https://accounts.google.com";

    private record Login(String sub, String email, String nonce, String challenge, String redirectUri) {
    }

    private final Map<String, Login> codes = new ConcurrentHashMap<>();
    private final RSAKey key;
    private final HttpServer server;

    /** Email nằm trong ID token, để chứng minh ứng dụng không dựa vào nó. */
    volatile String email = "ai-do@example.com";
    volatile String forgedNonce;

    FakeGoogle() throws Exception {
        key = new RSAKeyGenerator(2048).keyID("1").generate();
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/jwks", http -> respond(http, 200, new JWKSet(key.toPublicJWK()).toString()));
        server.createContext("/token", this::exchangeCode);
        server.start();
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String name) {
        if (!(bean instanceof ClientRegistrationRepository registrations)) {
            return bean;
        }
        String url = "http://localhost:" + server.getAddress().getPort();
        ClientRegistration real = registrations.findByRegistrationId("google");
        // Có thêm địa chỉ nào của Google thì phải giả lập ở đây trước, để test không gọi ra ngoài
        Assert.isNull(real.getProviderDetails().getUserInfoEndpoint().getUri(), "Chưa giả lập userinfo");
        return new InMemoryClientRegistrationRepository(
                ClientRegistration.withClientRegistration(real)
                        .authorizationUri(url + "/authorize").tokenUri(url + "/token").jwkSetUri(url + "/jwks")
                        .build());
    }

    /** Người dùng chọn một tài khoản trên trang của Google. Trả về địa chỉ mà Google đưa trình duyệt quay lại. */
    String signIn(String authorizationUrl, String sub) {
        Map<String, String> request = parameters(authorizationUrl.substring(authorizationUrl.indexOf('?') + 1));
        String code = UUID.randomUUID().toString();
        codes.put(code, new Login(sub, email, forgedNonce != null ? forgedNonce : request.get("nonce"),
                request.get("code_challenge"), request.get("redirect_uri")));
        return back(request).queryParam("code", code).build().toUriString();
    }

    String cancel(String authorizationUrl) {
        return back(parameters(authorizationUrl.substring(authorizationUrl.indexOf('?') + 1)))
                .queryParam("error", "access_denied").build().toUriString();
    }

    private static UriComponentsBuilder back(Map<String, String> request) {
        return UriComponentsBuilder.fromUriString(request.get("redirect_uri")).queryParam("state", request.get("state"));
    }

    private void exchangeCode(HttpExchange http) throws IOException {
        Map<String, String> form = parameters(
                new String(http.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        String credentials = "Basic " + Base64.getEncoder().encodeToString(
                (CLIENT_ID + ":" + CLIENT_SECRET).getBytes(StandardCharsets.UTF_8));
        Login login = codes.remove(form.get("code"));
        if (login == null || !login.redirectUri().equals(form.get("redirect_uri"))
                || !credentials.equals(http.getRequestHeaders().getFirst("Authorization"))
                || !sha256(form.get("code_verifier")).equals(login.challenge())) {
            respond(http, 400, "{\"error\": \"invalid_grant\"}");
            return;
        }
        respond(http, 200, """
                {"access_token": "google-access-token", "token_type": "Bearer", "expires_in": 3600, "scope": "openid",
                 "id_token": "%s"}
                """.formatted(idToken(login)));
    }

    private String idToken(Login login) {
        Instant now = Instant.now();
        SignedJWT token = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("1").build(),
                new JWTClaimsSet.Builder().issuer(ISSUER).audience(CLIENT_ID).subject(login.sub())
                        .claim("nonce", login.nonce()).claim("email", login.email()).claim("email_verified", true)
                        .issueTime(Date.from(now)).expirationTime(Date.from(now.plusSeconds(3600))).build());
        try {
            token.sign(new RSASSASigner(key));
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
        return token.serialize();
    }

    private static String sha256(String text) {
        try {
            return Base64.getUrlEncoder().withoutPadding().encodeToString(
                    MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.US_ASCII)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static Map<String, String> parameters(String query) {
        return Stream.of(query.split("&")).map(pair -> pair.split("=", 2))
                .collect(Collectors.toMap(pair -> pair[0], pair -> URLDecoder.decode(pair[1], StandardCharsets.UTF_8)));
    }

    private static void respond(HttpExchange http, int status, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        http.getResponseHeaders().set("Content-Type", "application/json");
        http.sendResponseHeaders(status, body.length);
        try (http) {
            http.getResponseBody().write(body);
        }
    }

    @Override
    public void destroy() {
        server.stop(0);
    }
}
