package com.mongo.chatsystem.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LastMessage {

    private String messageId;
    private String senderId;
    private String contentPreview;
    private MessageType type;
    private Instant createdAt;
}

