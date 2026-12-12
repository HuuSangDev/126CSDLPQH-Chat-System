package com.mongo.chatsystem.dto.response.message;

import java.util.List;

public record ReactionResponse(
        String emoji,
        int count,
        List<String> userIds,
        boolean reactedByMe
) {
}
