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
public class LeaveGroupResponse {

    private String conversationId;
    private boolean left;
    private boolean groupDeleted;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String newOwnerId;

    private int remainingMembers;
    private Instant leftAt;
}
