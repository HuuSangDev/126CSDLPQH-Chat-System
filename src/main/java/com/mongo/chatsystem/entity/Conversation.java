package com.mongo.chatsystem.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "conversations")
public class Conversation {

    @Id
    @Field(targetType = FieldType.OBJECT_ID)
    private String id;

    @Field("type")
    private ConversationType type;

    @Field("name")
    private String name;

    @Field("avatar")
    private String avatar;

    @Field("createdBy")
    private String createdBy;

    @Field("participants")
    @Builder.Default
    private List<Participant> participants = new ArrayList<>();

    @Field("lastMessage")
    private LastMessage lastMessage;

    @CreatedDate
    @Field("createdAt")
    private Instant createdAt;

    @LastModifiedDate
    @Field("updatedAt")
    private Instant updatedAt;
}

