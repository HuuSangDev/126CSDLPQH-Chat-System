package com.mongo.chatsystem.mapper;

import com.mongo.chatsystem.dto.response.message.MessageResponse;
import com.mongo.chatsystem.dto.response.message.ReactionResponse;
import com.mongo.chatsystem.entity.Message;
import com.mongo.chatsystem.entity.MessageReaction;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

import java.util.Collections;
import java.util.List;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface MessageMapper {

    MessageResponse toMessageResponse(Message message);

    default List<ReactionResponse> mapReactions(List<MessageReaction> reactions) {
        if (reactions == null || reactions.isEmpty()) {
            return Collections.emptyList();
        }
        return reactions.stream()
                .map(r -> {
                    List<String> ids = r.getUserIds() != null ? List.copyOf(r.getUserIds()) : Collections.emptyList();
                    return new ReactionResponse(r.getEmoji(), ids.size(), ids, false);
                })
                .toList();
    }
}
