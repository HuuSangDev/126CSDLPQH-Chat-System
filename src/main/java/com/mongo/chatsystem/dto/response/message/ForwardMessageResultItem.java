package com.mongo.chatsystem.dto.response.message;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ForwardMessageResultItem(
        String conversationId,
        boolean success,
        MessageResponse message,
        String error
) {
}
