package com.group_project.swiftroute.repository;

import com.group_project.swiftroute.model.Conversation;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

// Thread lookups by the two participant ids.
public interface ConversationRepository extends MongoRepository<Conversation, String> {

    Optional<Conversation> findByUserAIdAndUserBId(String userAId, String userBId);

    List<Conversation> findByUserAIdOrUserBIdOrderByLastMessageAtDesc(String userAId, String userBId);
}
