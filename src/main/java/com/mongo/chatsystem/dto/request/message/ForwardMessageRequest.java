package com.mongo.chatsystem.dto.request.message;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record ForwardMessageRequest(
        @NotEmpty(message = "conversationIds must not be empty")
        List<String> conversationIds
) {
}
