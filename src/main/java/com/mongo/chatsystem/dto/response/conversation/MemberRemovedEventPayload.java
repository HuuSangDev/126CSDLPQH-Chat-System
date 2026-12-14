package com.mongo.chatsystem.dto.response.conversation;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MemberRemovedEventPayload {

    private String event;
    private String type;
    private String conversationId;
    private String removedUserId;
    private String removedBy;
    private String reason;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String newOwnerId;

    private int totalMembers;
    private Instant timestamp;
}
