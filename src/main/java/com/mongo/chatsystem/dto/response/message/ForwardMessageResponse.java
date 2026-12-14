package com.mongo.chatsystem.dto.response.message;

import java.util.List;

public record ForwardMessageResponse(
        String sourceMessageId,
        int totalRequested,
        int successCount,
        int failureCount,
        List<ForwardMessageResultItem> results
) {
}
