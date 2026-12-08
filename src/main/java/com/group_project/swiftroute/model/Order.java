package com.group_project.swiftroute.model;

import java.util.ArrayList;
import java.util.List;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import lombok.Data;

@Data
@Document(collection = "orders")
public class Order {
    @Id
    private String id;

    @Field("order_id")
    private String orderId;

    @Field("tracking_id")
    private String trackingId;

    @Field("package")
    private PackageInfo packageDetails;

    private Sender sender;
    private Recipient recipient;
    private Payment payment;
    private StatusInfo status;
    private List<EventInfo> event;

    // Keep only timeline entries that actually carry a status.
    public List<EventInfo> getValidEvents() {
        if (event == null) {
            return null;
        }
        List<EventInfo> validList = new ArrayList<>();
        for (EventInfo ev : event) {
            if (ev.getFormattedCreatedAt() != null) {
                validList.add(ev);
            }
        }
        return validList;
    }

    // Date formatting helpers used by the templates.
    public String getCreatedString() {
        List<EventInfo> valid = getValidEvents();
        if (valid == null || valid.isEmpty()) {
            return null;
        }
        return valid.get(0).getFormattedCreatedAt();
    }

    public String getLatestUpdateString() {
        List<EventInfo> valid = getValidEvents();
        if (valid == null || valid.isEmpty()) {
            return null;
        }
        return valid.get(valid.size() - 1).getFormattedCreatedAt();
    }

    @Data
    public static class PackageInfo {
        private String service_type;
        private double weight_kg;
        private Dimensions dimensions_cm;
        private double volumetric_kg;
        private double chargeable_kg;
        private int round_kg;
        private double total_price;
    }

    @Data
    public static class Dimensions {
        private int length;
        private int width;
        private int height;
    }

    @Data
    public static class Sender {
        @Field("user_id")
        private String userId;
        private String name;
        private String phone;
        private Address address;
    }

    @Data
    public static class Recipient {
        private String name;
        private String phone;
        private Address address;
    }

    @Data
    public static class Address {
        private String flat;
        private String building;
        private String street;
        private String district;
        private String region;
    }

    @Data
    public static class Payment {
        private String payment_from;
        private String status;
    }

    @Data
    public static class StatusInfo {
        private String current_status;
    }

    @Data
    public static class EventInfo {
        private String status;
        private String note;
        private Object created_at;
        private String updated_by;

        public String getFormattedCreatedAt() {
            if (created_at == null) {
                return null;
            }

            java.util.TimeZone hktZone = java.util.TimeZone.getTimeZone("Asia/Hong_Kong");

            if (created_at instanceof java.util.Date) {
                java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy/MM/dd HH:mm:ss");
                sdf.setTimeZone(hktZone);
                return sdf.format((java.util.Date) created_at);
            }

            String raw = "";
            if (created_at instanceof java.util.Map) {
                Object dateVal = ((java.util.Map<?, ?>) created_at).get("$date");
                if (dateVal != null) {
                    raw = dateVal.toString();
                }
            } else {
                raw = created_at.toString();
            }

            if (raw.isEmpty() || raw.equals("null") || raw.trim().isEmpty() || raw.contains("$date=")) {
                return null;
            }

            try {
                java.time.OffsetDateTime odt = java.time.OffsetDateTime.parse(raw);
                java.time.ZonedDateTime hktZdt = odt.atZoneSameInstant(java.time.ZoneId.of("Asia/Hong_Kong"));
                return hktZdt.format(java.time.format.DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss"));
            } catch (Exception e1) {
                try {
                    java.time.LocalDateTime ldt = java.time.LocalDateTime.parse(raw);
                    return ldt.format(java.time.format.DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss"));
                } catch (Exception e2) {
                    return null;
                }
            }
        }
    }
}
