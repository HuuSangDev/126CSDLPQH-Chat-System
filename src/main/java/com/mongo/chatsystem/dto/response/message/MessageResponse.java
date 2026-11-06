package com.mongo.chatsystem.dto.response.message;

import com.mongo.chatsystem.entity.MessageType;

import java.time.Instant;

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

        Instant updatedAt
) {
}
