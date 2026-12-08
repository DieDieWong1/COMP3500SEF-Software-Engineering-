package com.group_project.swiftroute.model;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.util.Date;

// Read pointer for one user in one thread; drives the unread counts.
@Data
@Document(collection = "conversation_reads")
@CompoundIndex(name = "conv_user_idx",
        def = "{'conversation_id': 1, 'user_id': 1}",
        unique = true)
public class ConversationRead {

    @Id
    private String id;

    @Field("conversation_id")
    private String conversationId;

    @Field("user_id")
    private String userId;

    @Field("last_read_message_id")
    private String lastReadMessageId;

    @Field("read_at")
    private Date readAt;
}
