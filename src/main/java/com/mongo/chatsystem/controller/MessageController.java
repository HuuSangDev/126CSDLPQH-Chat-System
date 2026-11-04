package com.mongo.chatsystem.controller;

import com.mongo.chatsystem.configuration.SecurityUserProvider;
import com.mongo.chatsystem.dto.request.message.SendMessageRequest;
import com.mongo.chatsystem.dto.response.ApiResponse;
import com.mongo.chatsystem.dto.response.message.MessageResponse;
import com.mongo.chatsystem.service.MessageService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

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
}
