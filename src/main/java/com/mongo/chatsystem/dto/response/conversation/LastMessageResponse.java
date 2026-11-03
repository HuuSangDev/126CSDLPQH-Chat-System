package com.mongo.chatsystem.dto.response.conversation;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.mongo.chatsystem.entity.MessageType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class LastMessageResponse {

    private String id;
    private String senderId;
    private String content;
    private MessageType type;
    private Instant createdAt;
}

