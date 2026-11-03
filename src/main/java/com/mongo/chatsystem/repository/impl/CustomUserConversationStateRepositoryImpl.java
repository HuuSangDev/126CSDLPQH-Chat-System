package com.mongo.chatsystem.repository.impl;

import com.mongo.chatsystem.dto.request.conversation.ConversationCursor;
import com.mongo.chatsystem.entity.UserConversationState;
import com.mongo.chatsystem.repository.CustomUserConversationStateRepository;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class CustomUserConversationStateRepositoryImpl implements CustomUserConversationStateRepository {

    private final MongoTemplate mongoTemplate;

    @Override
    public List<UserConversationState> findStatesWithCursor(String userId, boolean archived, ConversationCursor cursor, int limit) {
        Criteria baseCriteria = Criteria.where("userId").is(userId)
                .and("archived").is(archived)
                .and("hidden").is(false);

        if (cursor != null) {
            Object idVal = ObjectId.isValid(cursor.getId()) ? new ObjectId(cursor.getId()) : cursor.getId();
            Instant cursorTime = cursor.getLastMessageAt() != null ? cursor.getLastMessageAt() : Instant.EPOCH;
            List<Criteria> orConditions = new ArrayList<>();

            if (cursor.isPinned()) {
                // Đang duyệt ở phần pinned = true
                // 1. Cùng pinned=true nhưng lastMessageAt nhỏ hơn
                orConditions.add(Criteria.where("pinned").is(true)
                        .and("lastMessageAt").lt(cursorTime));

                // 2. Cùng pinned=true, cùng lastMessageAt nhưng _id nhỏ hơn (tie-breaker)
                orConditions.add(Criteria.where("pinned").is(true)
                        .and("lastMessageAt").is(cursorTime)
                        .and("_id").lt(idVal));

                // 3. Hoặc chuyển sang phần pinned = false
                orConditions.add(Criteria.where("pinned").is(false));
            } else {
                // Đang duyệt ở phần pinned = false
                // 1. Cùng pinned=false nhưng lastMessageAt nhỏ hơn
                orConditions.add(Criteria.where("pinned").is(false)
                        .and("lastMessageAt").lt(cursorTime));

                // 2. Cùng pinned=false, cùng lastMessageAt nhưng _id nhỏ hơn (tie-breaker)
                orConditions.add(Criteria.where("pinned").is(false)
                        .and("lastMessageAt").is(cursorTime)
                        .and("_id").lt(idVal));
            }

            baseCriteria = new Criteria().andOperator(baseCriteria, new Criteria().orOperator(orConditions));
        }

        Query query = new Query(baseCriteria);
        query.with(Sort.by(
                Sort.Order.desc("pinned"),
                Sort.Order.desc("lastMessageAt"),
                Sort.Order.desc("_id")
        ));
        query.limit(limit);

        return mongoTemplate.find(query, UserConversationState.class);
    }
}
