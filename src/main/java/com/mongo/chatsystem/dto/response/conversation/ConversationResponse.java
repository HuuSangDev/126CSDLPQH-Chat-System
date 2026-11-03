package com.mongo.chatsystem.dto.response.conversation;

import com.mongo.chatsystem.entity.ConversationType;
import com.mongo.chatsystem.entity.LastMessage;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConversationResponse {

    private String id;
    private ConversationType type;
    private String name;
    private String avatar;
    private String createdBy;
    private List<ParticipantResponse> participants;
    private LastMessage lastMessage;
    private Instant createdAt;
    private Instant updatedAt;
}

