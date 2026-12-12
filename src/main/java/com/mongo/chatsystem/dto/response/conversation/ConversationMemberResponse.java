package com.mongo.chatsystem.dto.response.conversation;

import com.mongo.chatsystem.entity.ParticipantRole;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConversationMemberResponse {

    private String userId;
    private String username;
    private String displayName;
    private String avatar;
    private ParticipantRole role;
    private Instant joinedAt;
    private boolean online;
}
