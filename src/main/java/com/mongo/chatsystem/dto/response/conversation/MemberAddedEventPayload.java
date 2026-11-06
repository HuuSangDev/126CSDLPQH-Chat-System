package com.mongo.chatsystem.dto.response.conversation;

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
public class MemberAddedEventPayload {

    @Builder.Default
    private String event = "member.added";

    @Builder.Default
    private String type = "MEMBER_ADDED";

    private String conversationId;
    private String addedBy;
    private List<ParticipantResponse> added;
    private int totalMembers;
    private Instant timestamp;
}

