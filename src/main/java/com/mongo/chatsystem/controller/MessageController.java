package com.mongo.chatsystem.controller;

import com.mongo.chatsystem.configuration.SecurityUserProvider;
import com.mongo.chatsystem.dto.request.message.SendMessageRequest;
import com.mongo.chatsystem.dto.response.ApiResponse;
import com.mongo.chatsystem.dto.response.message.MessageListResponse;
import com.mongo.chatsystem.dto.response.message.MessageResponse;
import com.mongo.chatsystem.service.MessageService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/conversations/{conversationId}/messages")
@RequiredArgsConstructor
public class MessageController {

    private final MessageService messageService;
    private final SecurityUserProvider securityUserProvider;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<MessageResponse> sendMessage(
            @PathVariable String conversationId,
            @RequestBody @Valid SendMessageRequest request
    ) {
        String currentUserId = securityUserProvider.getCurrentUserId();
        MessageResponse result = messageService.sendMessage(currentUserId, conversationId, request);
        return ApiResponse.success("Message sent successfully", result);
    }


    @GetMapping
    public ApiResponse<MessageListResponse> getMessages(
            @PathVariable String conversationId,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "20") int limit
    ) {
        String currentUserId = securityUserProvider.getCurrentUserId();
        MessageListResponse result = messageService.getMessages(currentUserId, conversationId, cursor, limit);
        return ApiResponse.success("Retrieved message history successfully", result);
    }
}
