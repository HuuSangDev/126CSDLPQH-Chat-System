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
public class RemoveMemberResponse {

    private String conversationId;
    private String removedUserId;
    private int totalMembers;
    private Instant leftAt;
}
