package com.mongo.chatsystem.dto.response.message;

import java.util.List;

public record MessageListResponse(

        List<MessageResponse> items,
        String nextCursor,
        boolean hasNext
) {
}
