package com.mongo.chatsystem.dto.response.conversation;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MarkReadResponse {

    private String conversationId;
    private long lastReadSeq;
    private long unreadCount;
}
