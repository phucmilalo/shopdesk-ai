package com.shopdesk.realtime;

import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import com.jayway.jsonpath.JsonPath;
import com.shopdesk.IntegrationTest;
import com.shopdesk.TestAccounts;
import com.shopdesk.TestAccounts.Account;
import com.shopdesk.TestVisitors;
import com.shopdesk.TestVisitors.Visitor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.broker.SimpleBrokerMessageHandler;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Kết nối WebSocket thật tới máy chủ đang chạy. */
@IntegrationTest
class RealtimeTest {

    @LocalServerPort
    int port;
    @Autowired
    MockMvc mvc;
    @Autowired
    TestAccounts accounts;
    @Autowired
    TestVisitors visitors;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    SimpleBrokerMessageHandler broker;

    @Test
    void visitorAndStaffReceiveMessagesAndStatusChanges() throws Exception {
        Account owner = accounts.registerOwnerWithoutBot();
        Visitor visitor = visitors.start(owner);
        BlockingQueue<String> visitorInbox = listen(conversationTopic(visitor), "X-Visitor-Token", visitor.token());
        BlockingQueue<String> staffInbox = listen(shopTopic(owner), "Authorization", owner.bearer());

        visitors.send(visitor, "Xin chào");
        for (BlockingQueue<String> inbox : List.of(visitorInbox, staffInbox)) {
            String update = inbox.poll(5, TimeUnit.SECONDS);
            assertThat(JsonPath.<Integer>read(update, "$.conversationId")).isEqualTo(visitor.conversationId());
            assertThat(JsonPath.<String>read(update, "$.message.content")).isEqualTo("Xin chào");
        }

        mvc.perform(post("/api/conversations/{id}/claim", visitor.conversationId())
                .header("Authorization", owner.bearer()));
        assertThat(JsonPath.<String>read(visitorInbox.poll(5, TimeUnit.SECONDS), "$.status")).isEqualTo("ASSIGNED");
    }

    @Test
    void bothSidesSeeReceiptsRightAway() throws Exception {
        Account owner = accounts.registerOwnerWithoutBot();
        Visitor visitor = visitors.start(owner);
        int message = JsonPath.read(
                visitors.send(visitor, "Xin chào").andReturn().getResponse().getContentAsString(), "$.id");
        BlockingQueue<String> visitorInbox = listen(conversationTopic(visitor), "X-Visitor-Token", visitor.token());
        BlockingQueue<String> staffInbox = listen(shopTopic(owner), "Authorization", owner.bearer());

        mvc.perform(post("/api/conversations/delivered").header("Authorization", owner.bearer()));
        assertReceipt(visitorInbox, "AGENT", message, false);
        assertReceipt(staffInbox, "AGENT", message, false);

        visitors.acknowledge(visitor, message, true);
        assertReceipt(staffInbox, "CUSTOMER", message, true);

        // Báo lại lần nữa thì không có gì mới để đẩy đi
        visitors.acknowledge(visitor, message, true);
        visitors.send(visitor, "Tin sau");
        assertThat(JsonPath.<String>read(staffInbox.poll(5, TimeUnit.SECONDS), "$.message.content")).isEqualTo("Tin sau");
    }

    private static void assertReceipt(BlockingQueue<String> inbox, String reader, int messageId, boolean seen)
            throws Exception {
        String update = inbox.poll(5, TimeUnit.SECONDS);
        assertThat(JsonPath.<String>read(update, "$.receipt.reader")).isEqualTo(reader);
        assertThat(JsonPath.<Integer>read(update, "$.receipt.messageId")).isEqualTo(messageId);
        assertThat(JsonPath.<Boolean>read(update, "$.receipt.seen")).isEqualTo(seen);
    }

    @Test
    void visitorCannotListenToOthers() throws Exception {
        Account owner = accounts.registerOwner();
        Visitor visitor = visitors.start(owner);
        Visitor other = visitors.start(owner);

        assertRejected(conversationTopic(other), "X-Visitor-Token", visitor.token());
        assertRejected("/topic/conversations/*", "X-Visitor-Token", visitor.token());
        assertRejected("/topic/**", "X-Visitor-Token", visitor.token());
        assertRejected(shopTopic(owner), "X-Visitor-Token", visitor.token());
    }

    @Test
    void staffCannotListenToAnotherShop() throws Exception {
        Account owner = accounts.registerOwner();
        Account stranger = accounts.registerOwner();

        assertRejected(shopTopic(owner), "Authorization", stranger.bearer());
        assertRejected(shopTopic(owner), "Authorization", "Bearer token-gia");
    }

    @Test
    void messagesCannotBeSentThroughWebSocket() throws Exception {
        Visitor visitor = visitors.start(accounts.registerOwner());
        StompSession session = connect();

        session.send(conversationTopic(visitor), "giả làm nhân viên".getBytes(StandardCharsets.UTF_8));

        assertThat(waitUntil(() -> !session.isConnected())).isTrue();
    }

    private BlockingQueue<String> listen(String topic, String header, String credential) throws Exception {
        BlockingQueue<String> inbox = new LinkedBlockingQueue<>();
        subscribe(connect(), topic, header, credential, inbox);
        assertThat(waitUntil(() -> hasListener(topic))).isTrue();
        return inbox;
    }

    /** Bị từ chối thì máy chủ ngắt kết nối. */
    private void assertRejected(String topic, String header, String credential) throws Exception {
        StompSession session = connect();
        subscribe(session, topic, header, credential, new LinkedBlockingQueue<>());
        assertThat(waitUntil(() -> !session.isConnected())).as(topic).isTrue();
    }

    private StompSession connect() throws Exception {
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        return client.connectAsync("ws://localhost:" + port + "/ws", new StompSessionHandlerAdapter() {
            @Override
            public void handleException(StompSession session, StompCommand command, StompHeaders headers,
                    byte[] payload, Throwable exception) {
                // Mặc định Spring bỏ qua lỗi này trong im lặng, test sẽ chỉ thấy "không nhận được gì"
                exception.printStackTrace();
            }
        }).get(5, TimeUnit.SECONDS);
    }

    private static void subscribe(
            StompSession session, String topic, String header, String credential, BlockingQueue<String> inbox) {
        StompHeaders headers = new StompHeaders();
        headers.setDestination(topic);
        headers.set(header, credential);
        session.subscribe(headers, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return byte[].class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                inbox.add(new String((byte[]) payload, StandardCharsets.UTF_8));
            }
        });
    }

    private boolean hasListener(String topic) {
        SimpMessageHeaderAccessor headers = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
        headers.setDestination(topic);
        return !broker.getSubscriptionRegistry()
                .findSubscriptions(MessageBuilder.createMessage(new byte[0], headers.getMessageHeaders())).isEmpty();
    }

    private static boolean waitUntil(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline) {
                return false;
            }
            Thread.sleep(20);
        }
        return true;
    }

    private static String conversationTopic(Visitor visitor) {
        return "/topic/conversations/" + visitor.conversationId();
    }

    private String shopTopic(Account account) {
        return "/topic/shops/" + jdbc.queryForObject(
                "SELECT shop_id FROM users WHERE email = ?", Long.class, account.email());
    }
}
