package com.mongo.chatsystem.dto.request.conversation;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ArchiveConversationRequest {

    @NotNull(message = "archived must not be null")
    private Boolean archived;
}
