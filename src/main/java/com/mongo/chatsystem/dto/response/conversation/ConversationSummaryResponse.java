package com.mongo.chatsystem.dto.response.conversation;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.mongo.chatsystem.entity.ConversationType;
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
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ConversationSummaryResponse {

    private String id;
    private ConversationType type;
    private String name;
    private String avatar;
    private LastMessageResponse lastMessage;
    private long unreadCount;
    private boolean muted;
    private Instant mutedUntil;
    private boolean pinned;
    private boolean archived;
    private ParticipantRole myRole;
    private Instant lastMessageAt;
}

