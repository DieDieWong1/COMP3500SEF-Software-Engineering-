package com.group_project.swiftroute.model;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.util.Date;

// Log row for one alert delivery attempt (email in this prototype).
@Data
@Document(collection = "notification_deliveries")
public class NotificationDelivery {

    @Id
    private String id;

    @Field("notification_id")
    private String notificationId;

    @Field("shipment_id")
    private String shipmentId;

    private String channel;

    private String recipient;

    private String status;

    @Field("sent_at")
    private Date sentAt;
}
