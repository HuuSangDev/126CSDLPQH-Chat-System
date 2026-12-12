package com.mongo.chatsystem.dto.response.conversation;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConversationSettingsResponse {

    private boolean muted;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Instant mutedUntil;

    private boolean pinned;
    private boolean archived;
}
