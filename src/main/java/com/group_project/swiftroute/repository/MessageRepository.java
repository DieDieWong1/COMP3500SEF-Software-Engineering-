package com.group_project.swiftroute.repository;

import com.group_project.swiftroute.model.Message;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

// Message history, always ordered by creation time.
public interface MessageRepository extends MongoRepository<Message, String> {

    List<Message> findByConversationIdAndDeletedAtIsNullOrderByCreatedAtAsc(String conversationId);

    List<Message> findByConversationIdAndDeletedAtIsNullAndIdGreaterThanOrderByCreatedAtAsc(
            String conversationId, String afterId);

    long countByConversationIdAndDeletedAtIsNull(String conversationId);
}
