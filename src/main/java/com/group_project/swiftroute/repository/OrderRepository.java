package com.group_project.swiftroute.repository;

import com.group_project.swiftroute.model.Order;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.Optional;
import java.util.List;

public interface OrderRepository extends MongoRepository<Order, String> {
    Optional<Order> findByTrackingId(String trackingId);
    
    List<Order> findBySenderNameAndSenderPhone(String name, String phone);
    
    List<Order> findByRecipientNameAndRecipientPhone(String name, String phone);
    
    List<Order> findBySenderUserId(String userId);
    
    long countByTrackingIdStartingWith(String prefix);

    @Query("{ 'status.current_status': { '$regex': ?0, '$options': 'i' } }")
    List<Order> findByStatusCurrentStatusIgnoreCase(String status);

    @Query("{ '$or': [ " +
           "{ 'tracking_id': { '$regex': ?0, '$options': 'i' } }, " +
           "{ 'sender.name': { '$regex': ?0, '$options': 'i' } }, " +
           "{ 'recipient.name': { '$regex': ?0, '$options': 'i' } } " +
           "] }")
    List<Order> searchByKeyword(String keyword);

    @Query("{ '$and': [ " +
           "{ 'status.current_status': { '$regex': ?1, '$options': 'i' } }, " +
           "{ '$or': [ " +
           "{ 'tracking_id': { '$regex': ?0, '$options': 'i' } }, " +
           "{ 'sender.name': { '$regex': ?0, '$options': 'i' } }, " +
           "{ 'recipient.name': { '$regex': ?0, '$options': 'i' } } " +
           "] } " +
           "] }")
    List<Order> searchByKeywordAndStatus(String keyword, String status);
}
