package com.mongo.chatsystem.dto.response.message;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.mongo.chatsystem.entity.ForwardedFrom;
import com.mongo.chatsystem.entity.MessageType;

import java.time.Instant;
import java.util.Collections;
import java.util.List;

public record MessageResponse(

        String id,

        String conversationId,

        String senderId,

        String clientMsgId,

        long seq,

        MessageType type,

        String content,

        String replyTo,

        boolean edited,

        boolean deleted,

        Instant createdAt,

        Instant updatedAt,

        List<ReactionResponse> reactions,

        @JsonInclude(JsonInclude.Include.NON_NULL)
        ForwardedFrom forwardedFrom,

        long replyCount
) {
    public MessageResponse(
            String id,
            String conversationId,
            String senderId,
            String clientMsgId,
            long seq,
            MessageType type,
            String content,
            String replyTo,
            boolean edited,
            boolean deleted,
            Instant createdAt,
            Instant updatedAt
    ) {
        this(id, conversationId, senderId, clientMsgId, seq, type, content, replyTo, edited, deleted, createdAt, updatedAt, Collections.emptyList(), null, 0L);
    }

    public MessageResponse(
            String id,
            String conversationId,
            String senderId,
            String clientMsgId,
            long seq,
            MessageType type,
            String content,
            String replyTo,
            boolean edited,
            boolean deleted,
            Instant createdAt,
            Instant updatedAt,
            List<ReactionResponse> reactions
    ) {
        this(id, conversationId, senderId, clientMsgId, seq, type, content, replyTo, edited, deleted, createdAt, updatedAt, reactions, null, 0L);
    }
}
