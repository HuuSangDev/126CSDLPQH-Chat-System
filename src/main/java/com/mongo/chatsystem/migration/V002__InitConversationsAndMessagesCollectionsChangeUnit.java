package com.mongo.chatsystem.migration;

import io.mongock.api.annotations.ChangeUnit;
import io.mongock.api.annotations.Execution;
import io.mongock.api.annotations.RollbackExecution;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.CompoundIndexDefinition;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexOperations;

import java.time.Instant;
import java.util.Date;
import java.util.List;

/**
 * Mongock Migration V2: Khởi tạo Collections 'conversations' và 'messages',
 * thiết lập các Compound Indexes tối ưu và chèn dữ liệu mẫu.
 */
@ChangeUnit(id = "002_init_conversations_and_messages", order = "002", author = "sang")
public class V002__InitConversationsAndMessagesCollectionsChangeUnit {

    public static final String CONVERSATIONS_COLLECTION = "conversations";
    public static final String MESSAGES_COLLECTION = "messages";

    @Execution
    public void execution(MongoTemplate mongoTemplate) {
        // 1. Tạo Collections nếu chưa tồn tại
        if (!mongoTemplate.collectionExists(CONVERSATIONS_COLLECTION)) {
            mongoTemplate.createCollection(CONVERSATIONS_COLLECTION);
        }
        if (!mongoTemplate.collectionExists(MESSAGES_COLLECTION)) {
            mongoTemplate.createCollection(MESSAGES_COLLECTION);
        }

        // 2. Thiết lập Indexes cho Collection 'conversations'
        IndexOperations convIndexOps = mongoTemplate.indexOps(CONVERSATIONS_COLLECTION);

        // Compound Index quan trọng nhất: Lấy danh sách cuộc trò chuyện của một user sắp xếp theo tin nhắn mới nhất
        org.bson.Document convCompoundDoc = new org.bson.Document();
        convCompoundDoc.put("participants.userId", 1);
        convCompoundDoc.put("updatedAt", -1);
        convIndexOps.createIndex(new CompoundIndexDefinition(convCompoundDoc));

        convIndexOps.createIndex(new Index().on("type", Sort.Direction.ASC));
        convIndexOps.createIndex(new Index().on("createdBy", Sort.Direction.ASC));
        convIndexOps.createIndex(new Index().on("updatedAt", Sort.Direction.DESC));
        // Unique Sparse Index cho directKey để bảo vệ tính Idempotency và Race Condition cho DIRECT chat
        convIndexOps.createIndex(new Index().on("directKey", Sort.Direction.ASC).unique().sparse());

        // 3. Thiết lập Indexes cho Collection 'messages'
        IndexOperations msgIndexOps = mongoTemplate.indexOps(MESSAGES_COLLECTION);

        // 3.1 Compound Index cốt lõi: Phân trang theo seq giảm dần và đảm bảo tính duy nhất của seq trong conversation
        org.bson.Document msgSeqCompoundDoc = new org.bson.Document();
        msgSeqCompoundDoc.put("conversationId", 1);
        msgSeqCompoundDoc.put("seq", -1);
        msgIndexOps.createIndex(new CompoundIndexDefinition(msgSeqCompoundDoc).unique());

        // 3.2 Compound Unique Sparse Index: Chống gửi trùng lặp tin nhắn khi client retry với cùng clientMsgId
        org.bson.Document msgClientMsgIdCompoundDoc = new org.bson.Document();
        msgClientMsgIdCompoundDoc.put("conversationId", 1);
        msgClientMsgIdCompoundDoc.put("clientMsgId", 1);
        msgIndexOps.createIndex(new CompoundIndexDefinition(msgClientMsgIdCompoundDoc).unique().sparse());

        // 3.3 Compound Index phân trang theo thời gian tạo tin nhắn
        org.bson.Document msgCompoundDoc = new org.bson.Document();
        msgCompoundDoc.put("conversationId", 1);
        msgCompoundDoc.put("createdAt", -1);
        msgIndexOps.createIndex(new CompoundIndexDefinition(msgCompoundDoc));

        msgIndexOps.createIndex(new Index().on("senderId", Sort.Direction.ASC));
        msgIndexOps.createIndex(new Index().on("deleted", Sort.Direction.ASC));

        // 4. Khởi tạo dữ liệu mẫu (Seed Data)
        ObjectId directConvId = new ObjectId();
        ObjectId groupConvId = new ObjectId();
        ObjectId messageId1 = new ObjectId();
        ObjectId messageId2 = new ObjectId();

        // 4.1 Seed Conversation 1-1 (DIRECT)
        Document directConv = new Document()
                .append("_id", directConvId)
                .append("type", "DIRECT")
                .append("directKey", "user_id_1_user_id_2")
                .append("name", null)
                .append("avatar", null)
                .append("createdBy", "user_id_1")
                .append("participants", List.of(
                        new Document("userId", "user_id_1")
                                .append("role", "MEMBER")
                                .append("joinedAt", Date.from(Instant.parse("2026-11-02T08:00:00Z"))),
                        new Document("userId", "user_id_2")
                                .append("role", "MEMBER")
                                .append("joinedAt", Date.from(Instant.parse("2026-11-02T08:00:00Z")))
                ))
                .append("lastMessage", new Document()
                        .append("messageId", messageId1.toHexString())
                        .append("senderId", "user_id_1")
                        .append("contentPreview", "Hello!")
                        .append("type", "TEXT")
                        .append("createdAt", Date.from(Instant.parse("2026-11-02T08:30:00Z"))))
                .append("lastSeq", 2L)
                .append("lastMessageAt", Date.from(Instant.parse("2026-11-02T08:35:00Z")))
                .append("createdAt", Date.from(Instant.parse("2026-11-02T08:00:00Z")))
                .append("updatedAt", Date.from(Instant.parse("2026-11-02T08:30:00Z")));

        // 4.2 Seed Group Conversation (GROUP)
        Document groupConv = new Document()
                .append("_id", groupConvId)
                .append("type", "GROUP")
                .append("name", "Backend Java Team")
                .append("avatar", "https://cdn.example.com/group.png")
                .append("createdBy", "user_id_1")
                .append("participants", List.of(
                        new Document("userId", "user_id_1")
                                .append("role", "ADMIN")
                                .append("joinedAt", Date.from(Instant.parse("2026-11-02T08:00:00Z"))),
                        new Document("userId", "user_id_2")
                                .append("role", "MEMBER")
                                .append("joinedAt", Date.from(Instant.parse("2026-11-02T08:00:00Z"))),
                        new Document("userId", "user_id_3")
                                .append("role", "MEMBER")
                                .append("joinedAt", Date.from(Instant.parse("2026-11-02T08:00:00Z")))
                ))
                .append("lastSeq", 0L)
                .append("lastMessageAt", Date.from(Instant.parse("2026-11-02T08:00:00Z")))
                .append("createdAt", Date.from(Instant.parse("2026-11-02T08:00:00Z")))
                .append("updatedAt", Date.from(Instant.parse("2026-11-02T08:00:00Z")));

        mongoTemplate.getCollection(CONVERSATIONS_COLLECTION).insertMany(List.of(directConv, groupConv));

        // 4.3 Seed Text Message
        Document textMessage = new Document()
                .append("_id", messageId1)
                .append("conversationId", directConvId.toHexString())
                .append("senderId", "user_id_1")
                .append("clientMsgId", "cmsg_00000000-0000-0000-0000-000000000001")
                .append("seq", 1L)
                .append("type", "TEXT")
                .append("content", "Hello everyone!")
                .append("attachments", List.of())
                .append("replyTo", null)
                .append("edited", false)
                .append("deleted", false)
                .append("createdAt", Date.from(Instant.parse("2026-11-02T08:30:00Z")))
                .append("updatedAt", Date.from(Instant.parse("2026-11-02T08:30:00Z")));

        // 4.4 Seed Image Message (với file đính kèm)
        Document imageMessage = new Document()
                .append("_id", messageId2)
                .append("conversationId", directConvId.toHexString())
                .append("senderId", "user_id_2")
                .append("clientMsgId", "cmsg_00000000-0000-0000-0000-000000000002")
                .append("seq", 2L)
                .append("type", "IMAGE")
                .append("content", "Check this image!")
                .append("attachments", List.of(
                        new Document("fileName", "architecture.png")
                                .append("fileUrl", "https://cdn.example.com/architecture.png")
                                .append("mimeType", "image/png")
                                .append("size", 204800L)
                ))
                .append("replyTo", null)
                .append("edited", false)
                .append("deleted", false)
                .append("createdAt", Date.from(Instant.parse("2026-11-02T08:35:00Z")))
                .append("updatedAt", Date.from(Instant.parse("2026-11-02T08:35:00Z")));

        mongoTemplate.getCollection(MESSAGES_COLLECTION).insertMany(List.of(textMessage, imageMessage));
    }

    @RollbackExecution
    public void rollbackExecution(MongoTemplate mongoTemplate) {
        if (mongoTemplate.collectionExists(MESSAGES_COLLECTION)) {
            mongoTemplate.dropCollection(MESSAGES_COLLECTION);
        }
        if (mongoTemplate.collectionExists(CONVERSATIONS_COLLECTION)) {
            mongoTemplate.dropCollection(CONVERSATIONS_COLLECTION);
        }
    }
}

