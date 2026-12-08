package com.group_project.swiftroute.repository;

import com.group_project.swiftroute.model.Notification;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

// Alert queries for the bell panel.
public interface NotificationRepository extends MongoRepository<Notification, String> {

    List<Notification> findTop30ByUserIdOrderByCreatedAtDesc(String userId);

    long countByUserIdAndIsReadFalse(String userId);

    List<Notification> findByUserIdAndIsReadFalse(String userId);
}
