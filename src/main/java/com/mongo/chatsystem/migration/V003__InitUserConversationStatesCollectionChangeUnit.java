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

import java.util.Date;
import java.util.List;

/**
 * Mongock Migration V3: Khởi tạo Collection 'user_conversation_states',
 * thiết lập các Compound Indexes tối ưu và đồng bộ dữ liệu mẫu ban đầu.
 */
@ChangeUnit(id = "003_init_user_conversation_states", order = "003", author = "sang")
public class V003__InitUserConversationStatesCollectionChangeUnit {

    public static final String STATES_COLLECTION = "user_conversation_states";
    public static final String CONVERSATIONS_COLLECTION = "conversations";

    @Execution
    public void execution(MongoTemplate mongoTemplate) {
        // 1. Tạo Collection nếu chưa tồn tại
        if (!mongoTemplate.collectionExists(STATES_COLLECTION)) {
            mongoTemplate.createCollection(STATES_COLLECTION);
        }

        // 2. Thiết lập Indexes cho Collection 'user_conversation_states'
        IndexOperations stateIndexOps = mongoTemplate.indexOps(STATES_COLLECTION);

        // Unique Compound Index: Một user chỉ có 1 state duy nhất cho mỗi conversation
        Document uniqueCompoundDoc = new Document();
        uniqueCompoundDoc.put("userId", 1);
        uniqueCompoundDoc.put("conversationId", 1);
        stateIndexOps.createIndex(new CompoundIndexDefinition(uniqueCompoundDoc).unique());

        // Compound Index cốt lõi cho phân trang Cursor:
        // Filter: userId, archived, hidden
        // Sort: pinned DESC, lastMessageAt DESC, _id DESC
        Document paginationCompoundDoc = new Document();
        paginationCompoundDoc.put("userId", 1);
        paginationCompoundDoc.put("archived", 1);
        paginationCompoundDoc.put("hidden", 1);
        paginationCompoundDoc.put("pinned", -1);
        paginationCompoundDoc.put("lastMessageAt", -1);
        paginationCompoundDoc.put("_id", -1);
        stateIndexOps.createIndex(new CompoundIndexDefinition(paginationCompoundDoc));

        stateIndexOps.createIndex(new Index().on("conversationId", Sort.Direction.ASC));

        // 3. Khởi tạo / Đồng bộ trạng thái mẫu cho các conversations hiện có (Seed Data)
        List<Document> conversations = mongoTemplate.findAll(Document.class, CONVERSATIONS_COLLECTION);
        Date now = new Date();

        for (Document conv : conversations) {
            Object convIdObj = conv.get("_id");
            String convId = convIdObj != null ? convIdObj.toString() : null;
            if (convId == null) continue;

            Date lastMessageAt = conv.getDate("updatedAt");
            if (lastMessageAt == null) {
                lastMessageAt = conv.getDate("createdAt");
            }
            if (lastMessageAt == null) {
                lastMessageAt = now;
            }

            @SuppressWarnings("unchecked")
            List<Document> participants = (List<Document>) conv.get("participants");
            if (participants == null) continue;

            for (Document p : participants) {
                String userId = p.getString("userId");
                String role = p.getString("role");
                if (userId == null) continue;

                // Kiểm tra xem đã có state chưa
                Document existingState = mongoTemplate.findOne(
                        new org.springframework.data.mongodb.core.query.Query(
                                org.springframework.data.mongodb.core.query.Criteria.where("userId").is(userId)
                                        .and("conversationId").is(convId)
                        ),
                        Document.class,
                        STATES_COLLECTION
                );

                if (existingState == null) {
                    Document newState = new Document()
                            .append("_id", new ObjectId())
                            .append("userId", userId)
                            .append("conversationId", convId)
                            .append("pinned", false)
                            .append("muted", false)
                            .append("archived", false)
                            .append("hidden", false)
                            .append("lastReadSeq", 0L)
                            .append("myRole", role != null ? role : "MEMBER")
                            .append("lastMessageAt", lastMessageAt)
                            .append("updatedAt", now);

                    mongoTemplate.insert(newState, STATES_COLLECTION);
                }
            }
        }
    }

    @RollbackExecution
    public void rollback(MongoTemplate mongoTemplate) {
        if (mongoTemplate.collectionExists(STATES_COLLECTION)) {
            mongoTemplate.dropCollection(STATES_COLLECTION);
        }
    }
}

