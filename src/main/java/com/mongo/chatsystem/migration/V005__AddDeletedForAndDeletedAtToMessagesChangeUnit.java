package com.mongo.chatsystem.migration;

import io.mongock.api.annotations.ChangeUnit;
import io.mongock.api.annotations.Execution;
import io.mongock.api.annotations.RollbackExecution;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.util.Collections;

/**
 * Mongock Migration V5: Thêm các trường 'deletedFor', 'deletedAt', 'deletedBy' vào collection 'messages'.
 * - deletedFor: mảng userId của các thành viên đã ẩn tin nhắn ở phía họ (scope=me)
 * - deletedAt: thời điểm tin nhắn bị thu hồi cho mọi người (scope=all)
 * - deletedBy: userId của người thực hiện thu hồi tin nhắn
 * Backfill mảng rỗng [] cho 'deletedFor' đối với các messages đã tồn tại trong database.
 */
@ChangeUnit(id = "005_add_deleted_for_and_deleted_at_to_messages", order = "005", author = "sang")
public class V005__AddDeletedForAndDeletedAtToMessagesChangeUnit {

    public static final String MESSAGES_COLLECTION = "messages";

    @Execution
    public void execution(MongoTemplate mongoTemplate) {
        if (!mongoTemplate.collectionExists(MESSAGES_COLLECTION)) {
            mongoTemplate.createCollection(MESSAGES_COLLECTION);
        }

        // 1. Backfill deletedFor = [] cho toàn bộ message cũ chưa có trường deletedFor
        Document queryMissingDeletedFor = new Document("deletedFor", new Document("$exists", false));
        Document updateDefaultDeletedFor = new Document("$set", new Document("deletedFor", Collections.emptyList()));

        mongoTemplate.getCollection(MESSAGES_COLLECTION)
                .updateMany(queryMissingDeletedFor, updateDefaultDeletedFor);
    }

    @RollbackExecution
    public void rollbackExecution(MongoTemplate mongoTemplate) {
        if (mongoTemplate.collectionExists(MESSAGES_COLLECTION)) {
            Document unsetFields = new Document("$unset", new Document("deletedFor", "")
                    .append("deletedAt", "")
                    .append("deletedBy", ""));

            mongoTemplate.getCollection(MESSAGES_COLLECTION)
                    .updateMany(new Document(), unsetFields);
        }
    }
}

