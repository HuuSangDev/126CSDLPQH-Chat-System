package com.mongo.chatsystem.repository;

import com.mongo.chatsystem.entity.Message;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface MessageRepository extends MongoRepository<Message, String> {

    Optional<Message> findByConversationIdAndClientMsgId(String conversationId, String clientMsgId);

    List<Message> findByConversationIdAndDeletedFalseOrderBySeqDesc(String conversationId, Pageable pageable);

    List<Message> findByConversationIdAndSeqLessThanAndDeletedFalseOrderBySeqDesc(
            String conversationId, Long seq, Pageable pageable
    );

    List<Message> findByConversationIdOrderBySeqDesc(String conversationId, Pageable pageable);

    List<Message> findByConversationIdAndSeqLessThanOrderBySeqDesc(
            String conversationId, Long seq, Pageable pageable
    );

    List<Message> findByConversationIdAndDeletedFalseOrderByCreatedAtDesc(String conversationId, Pageable pageable);

    List<Message> findByConversationIdAndCreatedAtBeforeAndDeletedFalseOrderByCreatedAtDesc(
            String conversationId, Instant createdAt, Pageable pageable
    );

    long countByConversationIdAndDeletedFalse(String conversationId);

    List<Message> findByReplyToAndDeletedFalseOrderBySeqAsc(String replyTo, Pageable pageable);

    List<Message> findByReplyToAndSeqGreaterThanAndDeletedFalseOrderBySeqAsc(
            String replyTo, Long seq, Pageable pageable
    );

    long countByReplyToAndDeletedFalse(String replyTo);

    List<Message> findByReplyToInAndDeletedFalse(Collection<String> replyToIds);
}

