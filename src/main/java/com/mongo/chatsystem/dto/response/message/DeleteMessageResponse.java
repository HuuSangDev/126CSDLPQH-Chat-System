package com.mongo.chatsystem.dto.response.message;

import java.time.Instant;

public record DeleteMessageResponse(

        String messageId,
        String conversationId,
        String scope,
        boolean deleted,
        Instant deletedAt

) {
}
