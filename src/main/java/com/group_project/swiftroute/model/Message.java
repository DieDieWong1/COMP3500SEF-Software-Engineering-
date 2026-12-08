package com.group_project.swiftroute.model;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.util.Date;

// A chat message: normal text, a system notice or a transfer card.
@Data
@Document(collection = "messages")
public class Message {

    @Id
    private String id;

    @Indexed
    @Field("conversation_id")
    private String conversationId;

    @Field("sender_id")
    private String senderId;

    @Field("sender_name")
    private String senderName;

    private String body;

    private String kind = "text";

    @Field("transfer_to_user_id")
    private String transferToUserId;

    @Field("transfer_to_name")
    private String transferToName;

    @Indexed
    @Field("created_at")
    private Date createdAt;

    @Field("deleted_at")
    private Date deletedAt;
}
