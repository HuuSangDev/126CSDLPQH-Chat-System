package com.mongo.chatsystem.mapper;

import com.mongo.chatsystem.dto.response.conversation.LastMessageResponse;
import com.mongo.chatsystem.dto.response.conversation.OtherUserResponse;
import com.mongo.chatsystem.dto.response.conversation.ParticipantResponse;
import com.mongo.chatsystem.entity.LastMessage;
import com.mongo.chatsystem.entity.Participant;
import com.mongo.chatsystem.entity.User;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface ConversationMapper {

    @Mapping(target = "id", source = "messageId")
    @Mapping(target = "content", source = "contentPreview")
    LastMessageResponse toLastMessageResponse(LastMessage lastMessage);

    @Mapping(target = "online", source = "active")
    OtherUserResponse toOtherUserResponse(User user);

    ParticipantResponse toParticipantResponse(Participant participant);
}
