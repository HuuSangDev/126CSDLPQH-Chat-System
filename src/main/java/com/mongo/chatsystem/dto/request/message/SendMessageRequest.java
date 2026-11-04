package com.mongo.chatsystem.dto.request.message;

import com.mongo.chatsystem.entity.MessageType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SendMessageRequest(

        @NotBlank(message = "Client message ID is required")
        @Size(max = 100)
        String clientMsgId,

        @NotNull(message = "Message type is required")
        MessageType type,

        @Size(max = 10000, message = "Message content is too long")
        String content,

        String replyTo
) {
}
