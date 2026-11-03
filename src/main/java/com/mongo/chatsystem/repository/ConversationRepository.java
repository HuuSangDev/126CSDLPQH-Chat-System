package com.mongo.chatsystem.repository;

import com.mongo.chatsystem.entity.Conversation;
import com.mongo.chatsystem.entity.ConversationType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ConversationRepository extends MongoRepository<Conversation, String> {

    Optional<Conversation> findByDirectKey(String directKey);

    @Query("{ 'participants.userId': ?0 }")
    List<Conversation> findByParticipantUserId(String userId, Pageable pageable);

    @Query("{ 'type': 'DIRECT', 'participants.userId': { $all: [?0, ?1] } }")
    Optional<Conversation> findDirectConversationBetween(String userId1, String userId2);

    List<Conversation> findByType(ConversationType type);
}
