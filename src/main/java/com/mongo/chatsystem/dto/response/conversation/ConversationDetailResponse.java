package com.mongo.chatsystem.dto.response.conversation;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.mongo.chatsystem.entity.ConversationType;
import com.mongo.chatsystem.entity.ParticipantRole;
import com.mongo.chatsystem.enums.AddMemberPolicy;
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
public class ConversationDetailResponse {

    private String id;
    private ConversationType type;

    // Chỉ có khi type == DIRECT
    private OtherUserResponse otherUser;

    // Chỉ có khi type == GROUP
    private String name;
    private String avatar;
    private String description;
    private AddMemberPolicy addMemberPolicy;

    // Chung
    private int memberCount;
    private ParticipantRole myRole;
    private ConversationSettingsResponse settings;
    private long lastReadSeq;
    private long lastSeq;
    private Instant createdAt;
}

