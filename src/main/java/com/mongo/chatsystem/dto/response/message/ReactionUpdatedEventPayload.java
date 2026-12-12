package com.mongo.chatsystem.dto.response.message;

import java.time.Instant;
import java.util.List;

public record ReactionUpdatedEventPayload(
        String type,
        String conversationId,
        String messageId,
        List<ReactionResponse> reactions,
        Instant timestamp
) {
    public ReactionUpdatedEventPayload(String conversationId, String messageId, List<ReactionResponse> reactions, Instant timestamp) {
        this("REACTION_UPDATED", conversationId, messageId, reactions, timestamp);
    }
}
