package com.mongo.chatsystem.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Participant {

    private String userId;

    @Builder.Default
    private ParticipantRole role = ParticipantRole.MEMBER;

    @Builder.Default
    private Instant joinedAt = Instant.now();

    private Instant leftAt;

    public boolean isActive() {
        return leftAt == null;
    }
}

