package com.group_project.swiftroute.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Transient;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.util.Date;

// One message alert shown in the bell panel.
@Data
@Document(collection = "notifications")
public class Notification {

    @Id
    private String id;

    @Indexed
    @Field("user_id")
    private String userId;

    @Field("shipment_id")
    private String shipmentId;

    private String type;
    private String title;
    private String body;

    @Field("is_read")
    @JsonProperty("isRead")
    private boolean isRead = false;

    @Field("created_at")
    private Date createdAt;

    @Field("read_at")
    private Date readAt;

    @Transient
    @JsonProperty("trackingNumber")
    private String trackingNumber;
}
