package com.mongo.chatsystem.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.time.Instant;

/**
 * Quản lý trạng thái cá nhân của từng user trong từng cuộc trò chuyện.
 * Tách riêng collection này giúp tránh write contention trên document conversations chung
 * và hỗ trợ chỉ mục B-Tree tối ưu cho phân trang cursor.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "user_conversation_states")
@CompoundIndexes({
        // Đảm bảo mỗi user chỉ có đúng 1 state per conversation
        @CompoundIndex(name = "user_conversation_unique_idx", def = "{'userId': 1, 'conversationId': 1}", unique = true),
        // Compound index phục vụ phân trang cursor: filter userId, archived, hidden và sort pinned, lastMessageAt, _id
        @CompoundIndex(name = "user_conversation_pagination_idx", def = "{'userId': 1, 'archived': 1, 'hidden': 1, 'pinned': -1, 'lastMessageAt': -1, '_id': -1}")
})
public class UserConversationState {

    @Id
    @Field(targetType = FieldType.OBJECT_ID)
    private String id;

    @Indexed
    @Field("userId")
    private String userId;

    @Indexed
    @Field("conversationId")
    private String conversationId;

    @Builder.Default
    @Field("pinned")
    private boolean pinned = false;

    @Builder.Default
    @Field("muted")
    private boolean muted = false;

    @Field("mutedUntil")
    private Instant mutedUntil;

    @Builder.Default
    @Field("archived")
    private boolean archived = false;

    @Builder.Default
    @Field("hidden")
    private boolean hidden = false;

    /**
     * Mốc sequence tin nhắn tại thời điểm user ẩn cuộc trò chuyện.
     * Khi có tin nhắn mới (seq > hiddenAtSeq), cuộc trò chuyện sẽ tự động hiện lại (hidden = false).
     */
    @Field("hiddenAtSeq")
    private Long hiddenAtSeq;

    @Field("hiddenAt")
    private Instant hiddenAt;

    @Builder.Default
    @Field("lastReadSeq")
    private long lastReadSeq = 0L;

    @Field("myRole")
    private ParticipantRole myRole;

    /**
     * Denormalized từ Conversation để sort và pagination tức thì theo thời gian tin nhắn mới nhất
     */
    @Field("lastMessageAt")
    private Instant lastMessageAt;

    @LastModifiedDate
    @Field("updatedAt")
    private Instant updatedAt;
}
