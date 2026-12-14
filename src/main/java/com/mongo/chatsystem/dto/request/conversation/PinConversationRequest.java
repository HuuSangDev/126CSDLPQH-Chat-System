package com.mongo.chatsystem.dto.request.conversation;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PinConversationRequest {

    @NotNull(message = "pinned must not be null")
    private Boolean pinned;
}
