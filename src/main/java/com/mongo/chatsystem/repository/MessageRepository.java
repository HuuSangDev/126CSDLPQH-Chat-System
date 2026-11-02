package com.mongo.chatsystem.repository;

import com.mongo.chatsystem.entity.Message;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface MessageRepository extends MongoRepository<Message, String> {

    List<Message> findByConversationIdAndDeletedFalseOrderByCreatedAtDesc(String conversationId, Pageable pageable);

    List<Message> findByConversationIdAndCreatedAtBeforeAndDeletedFalseOrderByCreatedAtDesc(
            String conversationId, Instant createdAt, Pageable pageable
    );

    long countByConversationIdAndDeletedFalse(String conversationId);
}

