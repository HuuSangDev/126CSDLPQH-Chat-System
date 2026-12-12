package com.mongo.chatsystem.controller;

import com.mongo.chatsystem.configuration.SecurityUserProvider;
import com.mongo.chatsystem.dto.request.conversation.MarkReadRequest;
import com.mongo.chatsystem.dto.request.message.ForwardMessageRequest;
import com.mongo.chatsystem.dto.request.message.SendMessageRequest;
import com.mongo.chatsystem.dto.request.message.ToggleReactionRequest;
import com.mongo.chatsystem.dto.request.message.UpdateMessageRequest;
import com.mongo.chatsystem.dto.response.ApiResponse;
import com.mongo.chatsystem.dto.response.conversation.MarkReadResponse;
import com.mongo.chatsystem.dto.response.message.DeleteMessageResponse;
import com.mongo.chatsystem.dto.response.message.ForwardMessageResponse;
import com.mongo.chatsystem.dto.response.message.MessageListResponse;
import com.mongo.chatsystem.dto.response.message.MessageResponse;
import com.mongo.chatsystem.service.ConversationService;
import com.mongo.chatsystem.service.MessageService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class MessageController {

    private final MessageService messageService;
    private final ConversationService conversationService;
    private final SecurityUserProvider securityUserProvider;

    @PostMapping("/conversations/{conversationId}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<MessageResponse> sendMessage(
            @PathVariable String conversationId,
            @RequestBody @Valid SendMessageRequest request
    ) {
        String currentUserId = securityUserProvider.getCurrentUserId();
        MessageResponse result = messageService.sendMessage(currentUserId, conversationId, request);
        return ApiResponse.success("Message sent successfully", result);
    }

    @GetMapping("/conversations/{conversationId}/messages")
    public ApiResponse<MessageListResponse> getMessages(
            @PathVariable String conversationId,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "20") int limit
    ) {
        String currentUserId = securityUserProvider.getCurrentUserId();
        MessageListResponse result = messageService.getMessages(currentUserId, conversationId, cursor, limit);
        return ApiResponse.success("Retrieved message history successfully", result);
    }

    @GetMapping("/messages/{messageId}")
    public ApiResponse<MessageResponse> getMessageById(@PathVariable String messageId) {
        String currentUserId = securityUserProvider.getCurrentUserId();
        MessageResponse result = messageService.getMessageById(currentUserId, messageId);
        return ApiResponse.success("Retrieved message detail successfully", result);
    }

    @PostMapping("/messages/{messageId}/forward")
    public ApiResponse<ForwardMessageResponse> forwardMessage(
            @PathVariable String messageId,
            @RequestBody @Valid ForwardMessageRequest request
    ) {
        String currentUserId = securityUserProvider.getCurrentUserId();
        ForwardMessageResponse result = messageService.forwardMessage(currentUserId, messageId, request);
        return ApiResponse.success("Message forwarded", result);
    }

    @GetMapping("/messages/{messageId}/replies")
    public ApiResponse<MessageListResponse> getReplies(
            @PathVariable String messageId,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "20") int limit
    ) {
        String currentUserId = securityUserProvider.getCurrentUserId();
        MessageListResponse result = messageService.getReplies(currentUserId, messageId, cursor, limit);
        return ApiResponse.success("Retrieved message replies successfully", result);
    }

    @PatchMapping("/messages/{messageId}")
    public ApiResponse<MessageResponse> updateMessage(
            @PathVariable String messageId,
            @RequestBody @Valid UpdateMessageRequest request
    ) {
        String currentUserId = securityUserProvider.getCurrentUserId();
        MessageResponse result = messageService.updateMessage(currentUserId, messageId, request);
        return ApiResponse.success("Message updated successfully", result);
    }

    @DeleteMapping("/messages/{messageId}")
    public ApiResponse<DeleteMessageResponse> deleteMessage(
            @PathVariable String messageId,
            @RequestParam(defaultValue = "me") String scope
    ) {
        String currentUserId = securityUserProvider.getCurrentUserId();
        DeleteMessageResponse result = messageService.deleteMessage(currentUserId, messageId, scope);
        return ApiResponse.success("Message deleted successfully", result);
    }

    @PostMapping("/conversations/{conversationId}/messages/{messageId}/reactions")
    public ApiResponse<MessageResponse> toggleReaction(
            @PathVariable String conversationId,
            @PathVariable String messageId,
            @RequestBody @Valid ToggleReactionRequest request
    ) {
        String currentUserId = securityUserProvider.getCurrentUserId();
        MessageResponse result = messageService.toggleReaction(currentUserId, conversationId, messageId, request);
        return ApiResponse.success("Reaction updated successfully", result);
    }

    @PostMapping("/conversations/{conversationId}/messages/read")
    public ApiResponse<MarkReadResponse> markConversationMessagesRead(
            @PathVariable String conversationId,
            @RequestBody(required = false) MarkReadRequest request
    ) {
        String currentUserId = securityUserProvider.getCurrentUserId();
        MarkReadResponse result = conversationService.markAsRead(currentUserId, conversationId, request);
        return ApiResponse.success("Conversation marked as read", result);
    }
}
