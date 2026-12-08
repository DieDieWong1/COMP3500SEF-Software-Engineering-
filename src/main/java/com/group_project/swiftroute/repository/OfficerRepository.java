package com.group_project.swiftroute.repository;

import com.group_project.swiftroute.model.Officer;
import org.springframework.data.mongodb.repository.MongoRepository;
import java.util.Optional;

public interface OfficerRepository extends MongoRepository<Officer, String> {
    Optional<Officer> findByEmail(String email);

    Optional<Officer> findByOfficerId(String officerId);
}
