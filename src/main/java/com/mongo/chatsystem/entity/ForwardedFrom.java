package com.mongo.chatsystem.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.mongodb.core.mapping.Field;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ForwardedFrom {

    @Field("messageId")
    private String messageId;

    @Field("senderId")
    private String senderId;

    @Field("conversationId")
    private String conversationId;
}
