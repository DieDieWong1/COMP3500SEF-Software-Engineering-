package com.group_project.swiftroute.repository;

import com.group_project.swiftroute.model.NotificationDelivery;
import org.springframework.data.mongodb.repository.MongoRepository;

// Delivery log saves.
public interface NotificationDeliveryRepository
        extends MongoRepository<NotificationDelivery, String> {
}
