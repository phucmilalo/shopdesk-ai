package com.shopdesk.conversation;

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

/** Mã khách nằm trong header chứ không trong URL, vì URL hay bị ghi vào log. */
@RestController
@RequestMapping("/api/public")
class VisitorConversationController {

    private static final String VISITOR_TOKEN = "X-Visitor-Token";

    record VisitorMessage(@NotBlank @Size(max = 1000) String content) {
    }

    private final VisitorConversationService conversations;

    VisitorConversationController(VisitorConversationService conversations) {
        this.conversations = conversations;
    }

    @PostMapping("/shops/{key}/conversations")
    @ResponseStatus(HttpStatus.CREATED)
    StartedConversation start(@PathVariable String key) {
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
