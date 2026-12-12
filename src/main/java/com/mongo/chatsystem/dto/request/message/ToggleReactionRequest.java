package com.mongo.chatsystem.dto.request.message;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ToggleReactionRequest(
        @NotBlank(message = "Emoji must not be blank")
        @Size(max = 32, message = "Emoji must not exceed 32 characters")
        String emoji
) {
}
