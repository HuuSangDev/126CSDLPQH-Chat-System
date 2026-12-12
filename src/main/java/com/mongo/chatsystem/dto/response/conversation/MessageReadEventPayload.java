package com.mongo.chatsystem.dto.response.conversation;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MessageReadEventPayload {

    private String event;
    private String type;
    private String conversationId;
    private String userId;
    private long lastReadSeq;
    private long unreadCount;
    private Instant timestamp;
}
