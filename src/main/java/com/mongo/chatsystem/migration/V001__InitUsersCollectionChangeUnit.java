package com.mongo.chatsystem.migration;

import io.mongock.api.annotations.ChangeUnit;
import io.mongock.api.annotations.Execution;
import io.mongock.api.annotations.RollbackExecution;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexOperations;

import java.time.Instant;
import java.util.Date;

/**
 * Mongock Migration: Khởi tạo Collection 'users', thiết lập Indexes và dữ liệu mẫu ban đầu.
 */
@ChangeUnit(id = "001_init_users_collection", order = "001", author = "sang")
public class V001__InitUsersCollectionChangeUnit {

    public static final String COLLECTION_NAME = "users";

    @Execution
    public void execution(MongoTemplate mongoTemplate) {
        // 1. Tạo Collection 'users' nếu chưa tồn tại
        if (!mongoTemplate.collectionExists(COLLECTION_NAME)) {
            mongoTemplate.createCollection(COLLECTION_NAME);
        }

        // 2. Thiết lập Indexes tối ưu cho Collection 'users'
        IndexOperations indexOps = mongoTemplate.indexOps(COLLECTION_NAME);

        // Đảm bảo username là duy nhất (Unique Index)
        indexOps.createIndex(new Index().on("username", Sort.Direction.ASC).unique());

        // Đảm bảo email là duy nhất (Unique Index)
        indexOps.createIndex(new Index().on("email", Sort.Direction.ASC).unique());

        // Index cho trường status để tối ưu query lọc người dùng (ACTIVE, BLOCKED, ...)
        indexOps.createIndex(new Index().on("status", Sort.Direction.ASC));

        // Index cho trường isActive để tối ưu query lọc người dùng đang kích hoạt
        indexOps.createIndex(new Index().on("isActive", Sort.Direction.ASC));

        // Index cho trường createdAt để hỗ trợ sắp xếp/phân trang theo thời gian tạo
        indexOps.createIndex(new Index().on("createdAt", Sort.Direction.DESC));

        // 3. Khởi tạo Document người dùng mẫu (seed data)
        Document sampleUser = new Document()
                .append("_id", new ObjectId())
                .append("username", "sang")
                .append("email", "sang@gmail.com")
                .append("password", "$2a$10$hashed_password")
                .append("avatar", "https://cdn.example.com/avatar.png")
                .append("displayName", "Sang Le")
                .append("status", "ACTIVE")
                .append("isActive", true)
                .append("createdAt", Date.from(Instant.parse("2026-11-02T08:00:00Z")))
                .append("updatedAt", Date.from(Instant.parse("2026-11-02T08:00:00Z")));

        mongoTemplate.getCollection(COLLECTION_NAME).insertOne(sampleUser);
    }

    @RollbackExecution
    public void rollbackExecution(MongoTemplate mongoTemplate) {
        // Rollback: Xóa collection 'users' nếu migration thất bại hoặc cần rollback
        if (mongoTemplate.collectionExists(COLLECTION_NAME)) {
            mongoTemplate.dropCollection(COLLECTION_NAME);
        }
    }
}
