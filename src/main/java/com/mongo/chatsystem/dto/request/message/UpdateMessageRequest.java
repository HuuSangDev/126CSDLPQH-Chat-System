package com.mongo.chatsystem.dto.request.message;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateMessageRequest(

        @NotBlank(message = "Message content cannot be blank")
        @Size(max = 10000, message = "Message content is too long")
        String content
) {
}
