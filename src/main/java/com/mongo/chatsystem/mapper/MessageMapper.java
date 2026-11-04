package com.mongo.chatsystem.mapper;

import com.mongo.chatsystem.dto.response.message.MessageResponse;
import com.mongo.chatsystem.entity.Message;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface MessageMapper {

    MessageResponse toMessageResponse(Message message);


}
