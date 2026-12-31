package com.shopdesk.conversation;

import java.time.Duration;
import java.time.Instant;

import com.shopdesk.common.AttemptLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Mã khách nằm trong header chứ không trong URL, vì URL hay bị ghi vào log. */
@RestController
@RequestMapping("/api/public")
class VisitorConversationController {

    private static final String VISITOR_TOKEN = "X-Visitor-Token";

    record VisitorMessage(@NotBlank @Size(max = 1000) String content) {
    }

    record VisitorReceipt(long messageId, boolean seen) {
    }

    private final VisitorConversationService conversations;

    // Mỗi hội thoại mới chiếm một chỗ trong hàng chờ. Để 20 vì nhiều khách dùng mạng di động có thể chung một IP
    private final AttemptLimiter newConversations = new AttemptLimiter(20, Duration.ofHours(1));

    VisitorConversationController(VisitorConversationService conversations) {
        this.conversations = conversations;
    }

    @PostMapping("/shops/{key}/conversations")
    @ResponseStatus(HttpStatus.CREATED)
    StartedConversation start(@PathVariable String key, HttpServletRequest http) {
        if (!newConversations.tryAcquire(http.getRemoteAddr(), Instant.now())) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Mạng của bạn đã mở quá nhiều hội thoại, hãy thử lại sau một giờ");
        }
        return conversations.start(key);
    }

    @GetMapping("/conversations/{id}/messages")
    ConversationHistory read(@PathVariable long id, @RequestHeader(VISITOR_TOKEN) String token) {
        return conversations.read(id, token);
    }

    @PostMapping("/conversations/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    MessageResponse send(@PathVariable long id, @RequestHeader(VISITOR_TOKEN) String token,
            @Valid @RequestBody VisitorMessage message) {
        return conversations.send(id, token, message.content());
    }

    @PostMapping("/conversations/{id}/receipts")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void acknowledge(@PathVariable long id, @RequestHeader(VISITOR_TOKEN) String token,
            @RequestBody VisitorReceipt receipt) {
        conversations.acknowledge(id, token, receipt.messageId(), receipt.seen());
    }

    @PostMapping("/conversations/{id}/handoff")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void requestAgent(@PathVariable long id, @RequestHeader(VISITOR_TOKEN) String token) {
        conversations.requestAgent(id, token);
    }

    @PostMapping("/conversations/{id}/close")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void close(@PathVariable long id, @RequestHeader(VISITOR_TOKEN) String token) {
        conversations.close(id, token);
    }
}
