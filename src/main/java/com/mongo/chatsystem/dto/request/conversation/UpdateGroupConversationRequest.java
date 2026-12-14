package com.mongo.chatsystem.dto.request.conversation;

import com.mongo.chatsystem.enums.AddMemberPolicy;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateGroupConversationRequest {

    @Size(min = 1, max = 100, message = "Group name must be between 1 and 100 characters")
    private String name;

    private String avatar;

    @Size(max = 500, message = "Description must not exceed 500 characters")
    private String description;

    private AddMemberPolicy addMemberPolicy;

    public boolean hasUpdates() {
        return (name != null && !name.trim().isEmpty())
                || (avatar != null && !avatar.trim().isEmpty())
                || (description != null && !description.trim().isEmpty())
                || addMemberPolicy != null;
    }
}

