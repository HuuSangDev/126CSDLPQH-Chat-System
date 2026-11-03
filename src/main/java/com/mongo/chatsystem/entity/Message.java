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
@Document(collection = "messages")
public class Message {

    @Id
    @Field(targetType = FieldType.OBJECT_ID)
    private String id;

    @Field("conversationId")
    private String conversationId;

    @Field("senderId")
    private String senderId;

    @Field("type")
    @Builder.Default
    private MessageType type = MessageType.TEXT;

    @Field("content")
    private String content;

    @Field("attachments")
    @Builder.Default
    private List<Attachment> attachments = new ArrayList<>();

    @Field("replyTo")
    private String replyTo;

    @Field("edited")
    @Builder.Default
    private boolean edited = false;

    @Field("deleted")
    @Builder.Default
    private boolean deleted = false;

    @CreatedDate
    @Field("createdAt")
    private Instant createdAt;

    @LastModifiedDate
    @Field("updatedAt")
    private Instant updatedAt;
}

