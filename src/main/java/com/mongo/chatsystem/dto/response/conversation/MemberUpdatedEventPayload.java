package com.mongo.chatsystem.dto.response.conversation;

import com.fasterxml.jackson.annotation.JsonInclude;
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
public class MemberUpdatedEventPayload {

    private String event;
    private String type;
    private String conversationId;
    private String userId;
    private ParticipantRole role;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String previousOwnerId;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private ParticipantRole previousOwnerRole;

    private String updatedBy;
    private Instant timestamp;
}
