package com.group_project.swiftroute.service;

import com.group_project.swiftroute.model.Notification;
import com.group_project.swiftroute.model.NotificationDelivery;
import com.group_project.swiftroute.model.Order;
import com.group_project.swiftroute.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Message alert feature: bell list, unread counts, read state and delay notices.
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepo;
    private final NotificationDeliveryRepository deliveryRepo;
    private final OrderRepository orderRepo;
    private final UserRepository userRepo;

    // Last 30 alerts, newest first. Old Chinese rows are translated on the way out.
    public List<Map<String, Object>> list(String userId) {
        List<Notification> items = notificationRepo.findTop30ByUserIdOrderByCreatedAtDesc(userId);
        return items.stream().map(n -> {
            String trackingNumber = null;
            if (n.getShipmentId() != null && !n.getShipmentId().isBlank()) {
                trackingNumber = orderRepo.findById(n.getShipmentId())
                        .map(Order::getTrackingId)
                        .orElse(null);
            }

            String title = toEnglishTitle(n.getTitle());
            String body = toEnglishBody(n.getBody());
            if (!java.util.Objects.equals(title, n.getTitle())
                    || !java.util.Objects.equals(body, n.getBody())) {
                n.setTitle(title);
                n.setBody(body);
                notificationRepo.save(n);
            }

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", n.getId());
            row.put("shipmentId", n.getShipmentId());
            row.put("type", n.getType());
            row.put("title", title);
            row.put("body", body);
            row.put("isRead", n.isRead());
            row.put("createdAt", n.getCreatedAt());
            row.put("trackingNumber", trackingNumber);
            return row;
        }).toList();
    }

    // Count used by the bell badge.
    public long unread(String userId) {
        return notificationRepo.countByUserIdAndIsReadFalse(userId);
    }

    // Only the owner can mark an alert as read.
    public void markRead(String userId, String id) {
        notificationRepo.findById(id).ifPresent(n -> {
            if (userId.equals(n.getUserId()) && !n.isRead()) {
                n.setRead(true);
                n.setReadAt(new Date());
                notificationRepo.save(n);
            }
        });
    }

    // Bulk version used by the "Mark all read" button.
    public void markAllRead(String userId) {
        for (Notification n : notificationRepo.findByUserIdAndIsReadFalse(userId)) {
            n.setRead(true);
            n.setReadAt(new Date());
            notificationRepo.save(n);
        }
    }

    // One notification per status change, keyed to the order owner.
    public void notifyStatusChange(Order order, String newStatus) {
        if (order == null || order.getSender() == null) return;
        String userId = order.getSender().getUserId();
        if (userId == null) return;

        Notification n = new Notification();
        n.setUserId(userId);
        n.setShipmentId(order.getId());
        n.setType("status");
        n.setTitle("Shipment status update");
        n.setBody(order.getTrackingId() + ": " + newStatus);
        n.setCreatedAt(new Date());
        notificationRepo.save(n);
    }

    // Delay notice also writes an email delivery row for the log.
    public Notification delay(String shipmentId) {
        Order order = orderRepo.findById(shipmentId)
                .orElseThrow(() -> new IllegalArgumentException("Shipment not found."));

        if (order.getSender() == null || order.getSender().getUserId() == null) {
            throw new IllegalArgumentException("This shipment has no customer sender.");
        }
        String userId = order.getSender().getUserId();

        var userOpt = userRepo.findByUserId(userId);
        if (userOpt.isEmpty()) {
            throw new IllegalArgumentException("Customer account not found.");
        }
        String email = userOpt.get().getEmail();
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Customer has no registered email.");
        }

        String body = "Your shipment " + order.getTrackingId()
                + " is delayed. We will update the tracking status as soon as possible.";

        Notification n = new Notification();
        n.setUserId(userId);
        n.setShipmentId(shipmentId);
        n.setType("delay");
        n.setTitle("Delay notice");
        n.setBody(body);
        n.setCreatedAt(new Date());
        notificationRepo.save(n);

        NotificationDelivery d = new NotificationDelivery();
        d.setNotificationId(n.getId());
        d.setShipmentId(shipmentId);
        d.setChannel("email");
        d.setRecipient(email);
        d.setStatus("sent");
        d.setSentAt(new Date());
        deliveryRepo.save(d);

        return n;
    }

    // Older rows were saved before the UI was translated, so map them on read.
    private String toEnglishTitle(String title) {
        if (title == null) return null;
        return switch (title.trim()) {
            case "包裹狀態更新", "Shipment status updated" -> "Shipment status update";
            case "延誤通知" -> "Delay notice";
            case "聊天已轉接" -> "Chat transferred";
            default -> title;
        };
    }

    // Same translation for the body text.
    private String toEnglishBody(String body) {
        if (body == null || body.isBlank()) return body;

        java.util.regex.Matcher status =
                java.util.regex.Pattern.compile("^(.+?)：(.+)$").matcher(body);
        if (status.matches()) {
            return status.group(1) + ": " + status.group(2);
        }

        java.util.regex.Matcher delay =
                java.util.regex.Pattern.compile("^您的包裹\\s+(.+?)\\s+已延誤，我們會盡快更新追蹤狀態。$")
                        .matcher(body);
        if (delay.matches()) {
            return "Your shipment " + delay.group(1)
                    + " is delayed. We will update the tracking status as soon as possible.";
        }

        java.util.regex.Matcher transferZh =
                java.util.regex.Pattern.compile("^你的對話已轉接給\\s+(.+?)（(.+?)）。$")
                        .matcher(body);
        if (transferZh.matches()) {
            return "Your conversation was transferred to "
                    + transferZh.group(1) + " (" + transferZh.group(2) + ").";
        }

        java.util.regex.Matcher transferEn =
                java.util.regex.Pattern.compile("^Your chat was transferred to (.+) \\((.+)\\).$")
                        .matcher(body);
        if (transferEn.matches()) {
            return "Your conversation was transferred to "
                    + transferEn.group(1) + " (" + transferEn.group(2) + ").";
        }

        return body;
    }
}
