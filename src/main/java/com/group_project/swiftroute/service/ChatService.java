package com.group_project.swiftroute.service;

import com.group_project.swiftroute.model.Conversation;
import com.group_project.swiftroute.model.ConversationRead;
import com.group_project.swiftroute.model.Message;
import com.group_project.swiftroute.model.Notification;
import com.group_project.swiftroute.model.Officer;
import com.group_project.swiftroute.model.User;
import com.group_project.swiftroute.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;

// Chat box feature: contact list, message threads, unread counts, polling and staff transfer.
@Service
@RequiredArgsConstructor
public class ChatService {

    private final ConversationRepository conversationRepo;
    private final MessageRepository messageRepo;
    private final ConversationReadRepository readRepo;
    private final NotificationRepository notificationRepo;
    private final UserRepository userRepo;
    private final OfficerRepository officerRepo;

    // Small id/name/role holder passed between the service and the controller.
    public record Participant(String id, String name, String role) {}

    // Look up by business id first, then fall back to the Mongo document id.
    public Optional<Participant> findParticipant(String id) {
        if (id == null || id.isBlank() || "null".equals(id)) return Optional.empty();

        Optional<User> userOpt = userRepo.findByUserId(id);
        if (userOpt.isPresent()) {
            User u = userOpt.get();
            return Optional.of(new Participant(u.getUserId(), u.getName(), "customer"));
        }

        Optional<Officer> officerOpt = officerRepo.findByOfficerId(id);
        if (officerOpt.isPresent()) {
            Officer o = officerOpt.get();
            return Optional.of(new Participant(o.getOfficerId(), o.getName(), o.getRole()));
        }

        Optional<User> uById = userRepo.findById(id);
        if (uById.isPresent()) {
            User u = uById.get();
            String safeId = (u.getUserId() != null && !u.getUserId().isBlank()) ? u.getUserId() : u.getId();
            return Optional.of(new Participant(safeId, u.getName(), "customer"));
        }

        Optional<Officer> oById = officerRepo.findById(id);
        if (oById.isPresent()) {
            Officer o = oById.get();
            String safeId = (o.getOfficerId() != null && !o.getOfficerId().isBlank()) ? o.getOfficerId() : o.getId();
            return Optional.of(new Participant(safeId, o.getName(), o.getRole()));
        }

        return Optional.empty();
    }

    // Customers see all officers; officers see customers plus the other officers.
    public List<Map<String, Object>> contacts(String meId, String meRole) {
        List<Participant> pool = new ArrayList<>();

        if ("customer".equals(meRole)) {
            officerRepo.findAll().forEach(o -> {
                if (o.getOfficerId() != null) {
                    pool.add(new Participant(o.getOfficerId(), o.getName(), o.getRole()));
                }
            });
        } else {
            userRepo.findAll().forEach(u -> {
                String uid = (u.getUserId() != null && !u.getUserId().isBlank()) ? u.getUserId() : u.getId();
                if (uid != null) {
                    pool.add(new Participant(uid, u.getName(), "customer"));
                }
            });
            officerRepo.findAll().forEach(o -> {
                if (o.getOfficerId() != null && (meId == null || !meId.equals(o.getOfficerId()))) {
                    pool.add(new Participant(o.getOfficerId(), o.getName(), o.getRole()));
                }
            });
        }

        List<Map<String, Object>> result = new ArrayList<>();
        for (Participant p : pool) {
            Optional<Conversation> conv = findConversation(meId, p.id());
            long unread = 0;
            Date lastAt = null;
            String preview = null;

            if (conv.isPresent()) {
                unread = countUnread(conv.get().getId(), meId);
                lastAt = conv.get().getLastMessageAt();
                preview = conv.get().getLastMessagePreview();
            }

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", p.id());
            row.put("name", p.name());
            row.put("role", p.role());
            row.put("conversationId", conv.map(Conversation::getId).orElse(null));
            row.put("unread", unread);
            row.put("lastMessageAt", lastAt);
            row.put("lastPreview", preview);
            result.add(row);
        }

        result.sort((x, y) -> {
            Date xa = (Date) x.get("lastMessageAt");
            Date ya = (Date) y.get("lastMessageAt");
            if (xa == null && ya == null) return 0;
            if (xa == null) return 1;
            if (ya == null) return -1;
            return ya.compareTo(xa);
        });

        return result;
    }

    // Conversation id is built from both participant ids, so each pair shares one thread.
    public Map<String, Object> open(String meId, String meName, String meRole, String otherId) {
        Participant other = findParticipant(otherId)
                .orElseThrow(() -> new IllegalArgumentException("That account is not available."));
        if (otherId.equals(meId)) {
            throw new IllegalArgumentException("You cannot chat with yourself.");
        }
        if ("customer".equals(meRole) && "customer".equals(other.role())) {
            throw new IllegalArgumentException("Customers can only chat with staff.");
        }

        Conversation conv = getOrCreate(meId, otherId);
        List<Message> msgs = messageRepo
                .findByConversationIdAndDeletedAtIsNullOrderByCreatedAtAsc(conv.getId());

        if (!msgs.isEmpty()) {
            markRead(conv.getId(), meId, msgs.get(msgs.size() - 1).getId());
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("conversation_id", conv.getId());
        out.put("other", Map.of("id", other.id(), "name", other.name(), "role", other.role()));
        out.put("messages", msgs.stream().map(m -> toApi(m, meId)).toList());
        return out;
    }

    // Save the message and update the preview shown in the contact list.
    public Map<String, Object> send(String meId, String meName, String meRole,
                                    String toId, String body) {
        if (body == null || body.isBlank()) {
            throw new IllegalArgumentException("Type a message first.");
        }
        if (body.length() > 2000) {
            throw new IllegalArgumentException("Message is too long (2000 characters max).");
        }

        Participant other = findParticipant(toId)
                .orElseThrow(() -> new IllegalArgumentException("That account is not available."));
        if (otherIdEqualsMe(toId, meId)) {
            throw new IllegalArgumentException("You cannot chat with yourself.");
        }
        if ("customer".equals(meRole) && "customer".equals(other.role())) {
            throw new IllegalArgumentException("Customers can only chat with staff.");
        }

        Conversation conv = getOrCreate(meId, toId);

        Message m = new Message();
        m.setConversationId(conv.getId());
        m.setSenderId(meId);
        m.setSenderName(meName);
        m.setBody(body);
        m.setKind("text");
        m.setCreatedAt(new Date());
        messageRepo.save(m);

        conv.setLastMessageAt(m.getCreatedAt());
        conv.setLastMessagePreview(
                body.length() > 60 ? body.substring(0, 60) + "…" : body);
        conversationRepo.save(conv);

        return Map.of(
                "conversation_id", conv.getId(),
                "message", toApi(m, meId)
        );
    }

    // Only messages newer than after_id are returned, so the widget can append them.
    public Map<String, Object> poll(String meId, String conversationId, String afterId) {
        Conversation conv = conversationRepo.findById(conversationId)
                .orElseThrow(() -> new IllegalArgumentException("Conversation not found."));
        if (!conv.getUserAId().equals(meId) && !conv.getUserBId().equals(meId)) {
            throw new SecurityException("You do not have access to this conversation.");
        }

        List<Message> msgs;
        if (afterId != null && !afterId.isBlank() && !"null".equals(afterId)) {
            msgs = messageRepo.findByConversationIdAndDeletedAtIsNullAndIdGreaterThanOrderByCreatedAtAsc(
                    conversationId, afterId);
        } else {
            msgs = messageRepo.findByConversationIdAndDeletedAtIsNullOrderByCreatedAtAsc(conversationId);
        }

        return Map.of(
                "conversation_id", conversationId,
                "messages", msgs.stream().map(m -> toApi(m, meId)).toList()
        );
    }

    // Move the read pointer forward; it never moves backwards.
    public void markRead(String conversationId, String userId, String lastMessageId) {
        String last = lastMessageId;
        if (last == null) {
            List<Message> all = messageRepo
                    .findByConversationIdAndDeletedAtIsNullOrderByCreatedAtAsc(conversationId);
            if (!all.isEmpty()) {
                last = all.get(all.size() - 1).getId();
            }
        }

        ConversationRead r = readRepo
                .findByConversationIdAndUserId(conversationId, userId)
                .orElseGet(() -> {
                    ConversationRead n = new ConversationRead();
                    n.setConversationId(conversationId);
                    n.setUserId(userId);
                    return n;
                });

        if (last != null) {
            String prev = r.getLastReadMessageId();
            if (prev == null || last.compareTo(prev) > 0) {
                r.setLastReadMessageId(last);
            }
        }
        r.setReadAt(new Date());
        readRepo.save(r);
    }

    // Total unread across all threads, used by the floating chat badge.
    public long unread(String meId) {
        long total = 0;
        for (Conversation c :
                conversationRepo.findByUserAIdOrUserBIdOrderByLastMessageAtDesc(meId, meId)) {
            total += countUnread(c.getId(), meId);
        }
        return total;
    }

    // Leave a system message and a hand-off card, then alert the customer.
    public Map<String, Object> transfer(String staffId, String staffName,
                                        String conversationId, String toId, String note) {
        Conversation conv = conversationRepo.findById(conversationId)
                .orElseThrow(() -> new IllegalArgumentException("Conversation not found."));

        String partnerId = conv.getUserAId().equals(staffId)
                ? conv.getUserBId()
                : conv.getUserAId();
        Participant partner = findParticipant(partnerId)
                .orElseThrow(() -> new IllegalArgumentException("Customer not found."));
        if (!"customer".equals(partner.role())) {
            throw new IllegalArgumentException("This conversation has no client to transfer.");
        }

        Participant target = findParticipant(toId)
                .orElseThrow(() -> new IllegalArgumentException("That account is not available."));
        if ("customer".equals(target.role())) {
            throw new IllegalArgumentException("A client can only be transferred to staff or an admin.");
        }

        Conversation newConv = getOrCreate(partnerId, toId);

        String notice = staffName + " transferred " + partner.name() + " to you."
                + (note != null && !note.isBlank() ? " Note: " + note : "");
        Message sys = new Message();
        sys.setConversationId(newConv.getId());
        sys.setBody(notice);
        sys.setKind("system");
        sys.setCreatedAt(new Date());
        messageRepo.save(sys);

        if (!newConv.getId().equals(conversationId)) {
            String cardText = "Transferred " + partner.name() + " to " + target.name() + "."
                    + (note != null && !note.isBlank() ? " " + note : "");
            Message card = new Message();
            card.setConversationId(conversationId);
            card.setSenderId(staffId);
            card.setSenderName(staffName);
            card.setBody(cardText);
            card.setKind("transfer");
            card.setTransferToUserId(toId);
            card.setTransferToName(target.name());
            card.setCreatedAt(new Date());
            messageRepo.save(card);
        }

        Notification n = new Notification();
        n.setUserId(partnerId);
        n.setType("chat");
        n.setTitle("Chat transferred");
        n.setBody("Your conversation was transferred to " + target.name() + " (" + target.role() + ").");
        n.setCreatedAt(new Date());
        notificationRepo.save(n);

        return Map.of(
                "conversation_id", newConv.getId(),
                "to", Map.of("id", target.id(), "name", target.name(), "role", target.role()),
                "client", Map.of("id", partner.id(), "name", partner.name(), "role", partner.role())
        );
    }

    private boolean otherIdEqualsMe(String toId, String meId) {
        return toId.equals(meId);
    }

    // Count messages from the other side that are newer than the read pointer.
    private long countUnread(String conversationId, String meId) {
        String lastReadId = readRepo
                .findByConversationIdAndUserId(conversationId, meId)
                .map(ConversationRead::getLastReadMessageId)
                .orElse(null);

        List<Message> msgs = messageRepo
                .findByConversationIdAndDeletedAtIsNullOrderByCreatedAtAsc(conversationId);

        long count = 0;
        for (Message m : msgs) {
            if (Objects.equals(m.getSenderId(), meId)) continue;
            if (lastReadId == null || m.getId().compareTo(lastReadId) > 0) {
                count++;
            }
        }
        return count;
    }

    // Keyed by the two ids in sorted order, so A-B and B-A share the same thread.
    private Conversation getOrCreate(String a, String b) {
        String lo = a.compareTo(b) < 0 ? a : b;
        String hi = a.compareTo(b) < 0 ? b : a;
        return conversationRepo.findByUserAIdAndUserBId(lo, hi).orElseGet(() -> {
            Conversation c = new Conversation();
            c.setUserAId(lo);
            c.setUserBId(hi);
            return conversationRepo.save(c);
        });
    }

    // Same sorted pair used when building the contact list.
    private Optional<Conversation> findConversation(String a, String b) {
        String lo = a.compareTo(b) < 0 ? a : b;
        String hi = a.compareTo(b) < 0 ? b : a;
        return conversationRepo.findByUserAIdAndUserBId(lo, hi);
    }

    // Shape a message for the JSON response, including the "mine" flag.
    private Map<String, Object> toApi(Message m, String meId) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", m.getId());
        map.put("senderId", m.getSenderId());
        map.put("senderName", m.getSenderName());
        map.put("body", m.getBody());
        map.put("kind", m.getKind());
        map.put("at", m.getCreatedAt());
        map.put("mine", meId != null && meId.equals(m.getSenderId()));
        map.put("transferTo", m.getTransferToUserId() == null
                ? null
                : Map.of("id", m.getTransferToUserId(), "name", m.getTransferToName()));
        return map;
    }
}
