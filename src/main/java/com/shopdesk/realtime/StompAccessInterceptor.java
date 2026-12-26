package com.shopdesk.realtime;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.shopdesk.common.CurrentShop;
import com.shopdesk.conversation.VisitorConversationService;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

/**
 * Kiểm tra quyền mỗi khi trình duyệt xin nghe một kênh.
 * Khách nghe hội thoại của mình bằng mã khách, nhân viên nghe kênh của shop mình bằng access token.
 */
@Component
class StompAccessInterceptor implements ChannelInterceptor {

    static final String CONVERSATION_TOPIC = "/topic/conversations/";
    static final String SHOP_TOPIC = "/topic/shops/";

    /** Bắt buộc id là số: broker hiểu "/topic/conversations/*" là nghe mọi hội thoại. */
    private static final Pattern TOPIC = Pattern.compile("(/topic/conversations/|/topic/shops/)(\\d{1,18})");

    private final VisitorConversationService conversations;
    private final JwtDecoder jwtDecoder;

    StompAccessInterceptor(VisitorConversationService conversations, JwtDecoder jwtDecoder) {
        this.conversations = conversations;
        this.jwtDecoder = jwtDecoder;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor frame = StompHeaderAccessor.wrap(message);
        boolean allowed = switch (frame.getMessageType()) {
            case CONNECT, HEARTBEAT, UNSUBSCRIBE, DISCONNECT -> true;
            case SUBSCRIBE -> canListen(frame);
            // Tin nhắn chỉ gửi qua REST, để kiểm tra dữ liệu ở một chỗ
            default -> false;
        };
        if (!allowed) {
            throw new AccessDeniedException("Không có quyền");
        }
        return message;
    }

    private boolean canListen(StompHeaderAccessor frame) {
        Matcher topic = TOPIC.matcher(String.valueOf(frame.getDestination()));
        if (!topic.matches()) {
            return false;
        }
        long id = Long.parseLong(topic.group(2));
        return topic.group(1).equals(CONVERSATION_TOPIC)
                ? isVisitorOf(id, frame.getFirstNativeHeader("X-Visitor-Token"))
                : isStaffOf(id, frame.getFirstNativeHeader("Authorization"));
    }

    private boolean isVisitorOf(long conversationId, String visitorToken) {
        return visitorToken != null && conversations.hasAccess(conversationId, visitorToken);
    }

    private boolean isStaffOf(long shopId, String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return false;
        }
        try {
            Number tokenShopId = jwtDecoder.decode(authorization.substring(7)).getClaim(CurrentShop.SHOP_ID_CLAIM);
            return tokenShopId.longValue() == shopId;
        } catch (JwtException ex) {
            return false;
        }
    }
}
