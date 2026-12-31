package com.shopdesk.conversation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Nhân viên và chủ shop đều dùng được, nên không giới hạn vai trò. */
@RestController
@RequestMapping("/api/conversations")
class StaffConversationController {

    record StaffMessage(@NotBlank @Size(max = 4000) String content) {
    }

    record SeenMessage(long messageId) {
    }

    private final StaffConversationService conversations;

    StaffConversationController(StaffConversationService conversations) {
        this.conversations = conversations;
    }

    @GetMapping
    PagedModel<ConversationSummary> list(
            @RequestParam(required = false) ConversationStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return new PagedModel<>(conversations.list(status, page, size));
    }

    @GetMapping("/{id}/messages")
    StaffConversationView read(@PathVariable long id) {
        return conversations.read(id);
    }

    @PostMapping("/{id}/claim")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void claim(@PathVariable long id) {
        conversations.claim(id);
    }

    @PostMapping("/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    MessageResponse send(@PathVariable long id, @Valid @RequestBody StaffMessage message) {
        return conversations.send(id, message.content());
    }

    @PostMapping("/delivered")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void markDelivered() {
        conversations.markDelivered();
    }

    @PostMapping("/{id}/seen")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void markSeen(@PathVariable long id, @RequestBody SeenMessage message) {
        conversations.markSeen(id, message.messageId());
    }

    @PostMapping("/{id}/close")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void close(@PathVariable long id) {
        conversations.close(id);
    }
}
