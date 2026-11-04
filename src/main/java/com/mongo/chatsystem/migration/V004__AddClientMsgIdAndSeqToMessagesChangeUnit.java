package com.mongo.chatsystem.migration;

import io.mongock.api.annotations.ChangeUnit;
import io.mongock.api.annotations.Execution;
import io.mongock.api.annotations.RollbackExecution;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.CompoundIndexDefinition;
import org.springframework.data.mongodb.core.index.IndexOperations;

import java.util.List;

/**
 * Mongock Migration V4: Thêm 2 trường 'clientMsgId' và 'seq' vào collection 'messages'.
 * Đảm bảo compound indexes tối ưu:
 * - Compound Unique: { "conversationId": 1, "seq": -1 } (Đánh số thứ tự tin nhắn, phân trang, tính unread)
 * - Compound Unique Sparse: { "conversationId": 1, "clientMsgId": 1 } (Chống gửi trùng lặp - Idempotency)
 * Đồng thời backfill dữ liệu cho các tin nhắn và cuộc trò chuyện cũ đã tồn tại trong database.
 */
@ChangeUnit(id = "004_add_client_msg_id_and_seq_to_messages", order = "004", author = "sang")
public class V004__AddClientMsgIdAndSeqToMessagesChangeUnit {

    public static final String MESSAGES_COLLECTION = "messages";
    public static final String CONVERSATIONS_COLLECTION = "conversations";

    @Execution
    public void execution(MongoTemplate mongoTemplate) {
        if (!mongoTemplate.collectionExists(MESSAGES_COLLECTION)) {
            mongoTemplate.createCollection(MESSAGES_COLLECTION);
        }

        // 1. Backfill dữ liệu cho tin nhắn cũ (gán seq tuần tự và clientMsgId nếu chưa có)
        List<Document> conversations = mongoTemplate.findAll(Document.class, CONVERSATIONS_COLLECTION);
        for (Document conv : conversations) {
            Object convIdObj = conv.get("_id");
            String convIdStr = convIdObj instanceof ObjectId ? ((ObjectId) convIdObj).toHexString() : convIdObj.toString();

            // Tìm toàn bộ tin nhắn thuộc conversation này, sắp xếp tăng dần theo createdAt
            Document query = new Document("conversationId", convIdStr);
            Document sort = new Document("createdAt", 1).append("_id", 1);

            List<Document> messages = mongoTemplate.getCollection(MESSAGES_COLLECTION)
                    .find(query)
                    .sort(sort)
                    .into(new java.util.ArrayList<>());

            long currentSeq = 0L;
            for (Document msg : messages) {
                currentSeq++;
                boolean needUpdate = false;
                Document updateFields = new Document();

                if (!msg.containsKey("seq") || msg.get("seq") == null) {
                    updateFields.append("seq", currentSeq);
                    needUpdate = true;
                } else {
                    currentSeq = ((Number) msg.get("seq")).longValue();
                }

                if (!msg.containsKey("clientMsgId") || msg.get("clientMsgId") == null) {
                    Object msgId = msg.get("_id");
                    updateFields.append("clientMsgId", "cmsg_legacy_" + msgId);
                    needUpdate = true;
                }

                if (needUpdate) {
                    mongoTemplate.getCollection(MESSAGES_COLLECTION).updateOne(
                            new Document("_id", msg.get("_id")),
                            new Document("$set", updateFields)
                    );
                }
            }

            // Cập nhật lastSeq vào conversation
            if (!conv.containsKey("lastSeq") || conv.get("lastSeq") == null || ((Number) conv.get("lastSeq")).longValue() < currentSeq) {
                mongoTemplate.getCollection(CONVERSATIONS_COLLECTION).updateOne(
                        new Document("_id", convIdObj),
                        new Document("$set", new Document("lastSeq", currentSeq))
                );
            }
        }

        // 2. Thiết lập Compound Indexes trên collection 'messages'
        IndexOperations msgIndexOps = mongoTemplate.indexOps(MESSAGES_COLLECTION);

        // 2.1 Compound Index: Phân trang theo seq giảm dần và đảm bảo seq duy nhất trong 1 conversation
        Document msgSeqCompoundDoc = new Document();
        msgSeqCompoundDoc.put("conversationId", 1);
        msgSeqCompoundDoc.put("seq", -1);
        try {
            msgIndexOps.createIndex(new CompoundIndexDefinition(msgSeqCompoundDoc).unique().named("msg_conv_seq_idx"));
        } catch (Exception ignored) {
            // Index có thể đã tồn tại từ V002
        }

        // 2.2 Compound Unique Sparse Index: Chống gửi trùng lặp clientMsgId
        Document msgClientMsgIdCompoundDoc = new Document();
        msgClientMsgIdCompoundDoc.put("conversationId", 1);
        msgClientMsgIdCompoundDoc.put("clientMsgId", 1);
        try {
            msgIndexOps.createIndex(new CompoundIndexDefinition(msgClientMsgIdCompoundDoc).unique().sparse().named("msg_conv_client_msg_id_idx"));
        } catch (Exception ignored) {
            // Index có thể đã tồn tại từ V002
        }
    }

    @RollbackExecution
    public void rollbackExecution(MongoTemplate mongoTemplate) {
        if (mongoTemplate.collectionExists(MESSAGES_COLLECTION)) {
            IndexOperations msgIndexOps = mongoTemplate.indexOps(MESSAGES_COLLECTION);
            try {
                msgIndexOps.dropIndex("msg_conv_seq_idx");
            } catch (Exception ignored) {}
            try {
                msgIndexOps.dropIndex("msg_conv_client_msg_id_idx");
            } catch (Exception ignored) {}
        }
    }
}

