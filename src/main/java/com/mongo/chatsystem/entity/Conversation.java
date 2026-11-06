package com.mongo.chatsystem.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.Indexed;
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

    @Field("description")
    private String description;

    @Field("avatar")
    private String avatar;

    @Field("createdBy")
    private String createdBy;

    /**
     * Khóa định danh cặp DIRECT đã chuẩn hóa (userA_userB với userA < userB theo bảng chữ cái).
     * Chỉ có giá trị khi type = DIRECT, là null với GROUP.
     * Kết hợp Unique Sparse Index để đảm bảo tính duy nhất (Idempotency) và chống Race Condition ở cấp độ Database.
     */
    @Indexed(unique = true, sparse = true)
    @Field("directKey")
    private String directKey;

    @Field("participants")
    @Builder.Default
    private List<Participant> participants = new ArrayList<>();

    @Builder.Default
    @Field("addMemberPolicy")
    private com.mongo.chatsystem.enums.AddMemberPolicy addMemberPolicy = com.mongo.chatsystem.enums.AddMemberPolicy.ADMIN_ONLY;

    public com.mongo.chatsystem.enums.AddMemberPolicy getAddMemberPolicy() {
        return addMemberPolicy != null ? addMemberPolicy : com.mongo.chatsystem.enums.AddMemberPolicy.ADMIN_ONLY;
    }

    @Field("lastMessage")
    private LastMessage lastMessage;

    @Builder.Default
    @Field("lastSeq")
    private Long lastSeq = 0L;

    @Field("lastMessageAt")
    private Instant lastMessageAt;

    /**
     * Cờ đánh dấu nhóm chat đã bị giải tán (soft delete) bởi OWNER
     */
    @Builder.Default
    @Field("deleted")
    private boolean deleted = false;

    @Field("deletedAt")
    private Instant deletedAt;

    @Field("deletedBy")
    private String deletedBy;

    @CreatedDate
    @Field("createdAt")
    private Instant createdAt;

    @LastModifiedDate
    @Field("updatedAt")
    private Instant updatedAt;
}
