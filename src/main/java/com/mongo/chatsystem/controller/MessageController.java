package com.mongo.chatsystem.controller;

import com.mongo.chatsystem.configuration.SecurityUserProvider;
import com.mongo.chatsystem.dto.request.message.SendMessageRequest;
import com.mongo.chatsystem.dto.request.message.UpdateMessageRequest;
import com.mongo.chatsystem.dto.response.ApiResponse;
import com.mongo.chatsystem.dto.response.message.DeleteMessageResponse;
import com.mongo.chatsystem.dto.response.message.MessageListResponse;
import com.mongo.chatsystem.dto.response.message.MessageResponse;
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
}
