package com.group_project.swiftroute.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import lombok.Data;
import java.util.Date;

@Data
@Document(collection = "users")
public class User {
    @Id
    private String id;

    @Field("user_id")
    private String userId;

    private String name;
    private String email;
    private String password;
    private String phone;
    private String role;

    @Field("created_at")
    private Date createdAt;

    @Field("latest_update")
    private Date latestUpdate;
}
