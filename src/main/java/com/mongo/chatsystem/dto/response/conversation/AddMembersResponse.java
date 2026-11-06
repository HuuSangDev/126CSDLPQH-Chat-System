package com.mongo.chatsystem.dto.response.conversation;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AddMembersResponse {

    private List<ParticipantResponse> added;
    private List<SkippedMemberResponse> skipped;
    private int totalMembers;
}

