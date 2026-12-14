package com.mongo.chatsystem.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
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
@CompoundIndexes({
        // 1. Phân trang tin nhắn siêu tốc theo sequence giảm dần và bảo đảm seq duy nhất trong 1 conversation
        @CompoundIndex(name = "msg_conv_seq_idx", def = "{'conversationId': 1, 'seq': -1}", unique = true),
        // 2. Chống gửi trùng lặp (Idempotency) khi client retry với cùng clientMsgId trong cùng conversation
        @CompoundIndex(name = "msg_conv_client_msg_id_idx", def = "{'conversationId': 1, 'clientMsgId': 1}", unique = true, sparse = true),
        // 3. Phân trang dự phòng theo thời gian tạo tin nhắn
        @CompoundIndex(name = "msg_conv_created_at_idx", def = "{'conversationId': 1, 'createdAt': -1}"),
        // 4. Index phục vụ truy vấn danh sách replies theo message gốc và seq
        @CompoundIndex(name = "msg_reply_to_seq_idx", def = "{'replyTo': 1, 'seq': 1}")
})
public class Message {

    @Id
    @Field(targetType = FieldType.OBJECT_ID)
    private String id;

    @Field("conversationId")
    private String conversationId;

    @Field("senderId")
    private String senderId;

    /**
     * ID tin nhắn do phía client tự sinh (UUID v4) trước khi gửi.
     * Dùng làm Idempotency Key để chống gửi trùng lặp khi client bị mất kết nối mạng và retry.
     */
    @Field("clientMsgId")
    private String clientMsgId;

    /**
     * Số thứ tự tuần tự tăng dần (Monotonically Increasing Sequence: 1, 2, 3...) của tin nhắn trong cuộc trò chuyện.
     * Dùng để phân trang con trỏ tin nhắn chính xác và tính unreadCount = lastSeq - lastReadSeq.
     */
    @Field("seq")
    private Long seq;

    @Field("type")
    @Builder.Default
    private MessageType type = MessageType.TEXT;

    @Field("content")
    private String content;

    @Field("attachments")
    @Builder.Default
    private List<Attachment> attachments = new ArrayList<>();

    @Field("reactions")
    @Builder.Default
    private List<MessageReaction> reactions = new ArrayList<>();

    @Field("replyTo")
    private String replyTo;

    @Field("forwardedFrom")
    private ForwardedFrom forwardedFrom;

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


    @Field("deletedFor")
    @Builder.Default
    private List<String> deletedFor = new ArrayList<>();

    @Field("deletedAt")
    private Instant deletedAt;

    @Field("deletedBy")
    private String deletedBy;
}
