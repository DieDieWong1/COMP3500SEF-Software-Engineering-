package com.group_project.swiftroute.repository;

import com.group_project.swiftroute.model.ConversationRead;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

// Read pointer lookups per user and thread.
public interface ConversationReadRepository extends MongoRepository<ConversationRead, String> {

    Optional<ConversationRead> findByConversationIdAndUserId(String conversationId, String userId);
}
