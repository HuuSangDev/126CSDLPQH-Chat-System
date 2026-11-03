package com.mongo.chatsystem.dto.response.conversation;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.mongo.chatsystem.entity.ConversationType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class DeleteConversationResponse {

    private String conversationId;
    private ConversationType type;

    /**
     * Hành động đã thực hiện: "HIDDEN" (ẩn phía mình) hoặc "DISBANDED" (giải tán toàn nhóm).
     */
    private String action;

    private boolean hidden;
    private boolean deleted;
}

