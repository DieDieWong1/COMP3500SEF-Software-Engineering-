package com.group_project.swiftroute.model;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import java.util.Date;

@Data
@Document(collection = "officers")
public class Officer {
    @Id
    private String id;

    @Field("officer_id")
    private String officerId;
    private String name;
    private String email;
    private String phone;
    private String password;
    private String role;

    @Field("created_at")
    private Date createdAt;

    @Field("latest_update")
    private Date latestUpdate;
}
