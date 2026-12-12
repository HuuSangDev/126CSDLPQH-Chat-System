package com.mongo.chatsystem.repository;

import com.mongo.chatsystem.entity.UserConversationState;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserConversationStateRepository extends MongoRepository<UserConversationState, String>, CustomUserConversationStateRepository {

    Optional<UserConversationState> findByUserIdAndConversationId(String userId, String conversationId);

    List<UserConversationState> findByConversationId(String conversationId);

    List<UserConversationState> findByUserId(String userId);

    long countByUserIdAndPinnedTrueAndHiddenFalse(String userId);

    void deleteByConversationId(String conversationId);
}

