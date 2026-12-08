package com.group_project.swiftroute.repository;

import com.group_project.swiftroute.model.User;
import org.springframework.data.mongodb.repository.MongoRepository;
import java.util.Optional;

public interface UserRepository extends MongoRepository<User, String> {
    Optional<User> findByEmail(String email);

    Optional<User> findByUserId(String userId);
}
