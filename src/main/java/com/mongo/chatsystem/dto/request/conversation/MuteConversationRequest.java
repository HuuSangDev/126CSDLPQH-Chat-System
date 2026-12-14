package com.mongo.chatsystem.dto.request.conversation;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MuteConversationRequest {

    @NotNull(message = "muted must not be null")
    private Boolean muted;

    private Instant mutedUntil;
}
