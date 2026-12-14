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
public class ConversationMemberListResponse {

    private List<ConversationMemberResponse> items;
    private String nextCursor;
    private boolean hasNext;
    private int totalCount;
}
