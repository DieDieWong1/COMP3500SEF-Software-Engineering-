package com.group_project.swiftroute.model;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.util.Date;

// One chat thread between two participants (ids stored in sorted order).
@Data
@Document(collection = "conversations")
@CompoundIndex(name = "pair_idx",
        def = "{'user_a_id': 1, 'user_b_id': 1}",
        unique = true)
public class Conversation {

    @Id
    private String id;

    @Field("user_a_id")
    private String userAId;

    @Field("user_b_id")
    private String userBId;

    private String subject;

    @Field("last_message_at")
    private Date lastMessageAt;

    @Field("last_message_preview")
    private String lastMessagePreview;
}
