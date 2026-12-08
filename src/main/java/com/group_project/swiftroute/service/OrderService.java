package com.group_project.swiftroute.service;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import com.group_project.swiftroute.model.Order;
import com.group_project.swiftroute.repository.OrderRepository;
import com.group_project.swiftroute.repository.UserRepository;
import com.group_project.swiftroute.repository.OfficerRepository;

import java.util.List;
import java.util.Date;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class OrderService {

    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final OfficerRepository officerRepository;

    public Order getOrderByTrackingId(String trackingId) {
        return orderRepository.findByTrackingId(trackingId).orElse(null);
    }

    public Order getOrderByTrackingIdOrId(String key) {
        if (key == null || key.isBlank()) return null;
        Order byTracking = getOrderByTrackingId(key.trim());
        if (byTracking != null) return byTracking;
        return orderRepository.findById(key.trim()).orElse(null);
    }

    public Order getOrderByContact(String name, String phone) {
        List<Order> senderOrders = orderRepository.findBySenderNameAndSenderPhone(name, phone);
        if (senderOrders != null && !senderOrders.isEmpty()) {
            return senderOrders.get(0);
        }

        List<Order> recipientOrders = orderRepository.findByRecipientNameAndRecipientPhone(name, phone);
        if (recipientOrders != null && !recipientOrders.isEmpty()) {
            return recipientOrders.get(0);
        }

        return null;
    }

    public List<Order> getStaffShipments(String keyword, String status) {
        boolean hasKeyword = keyword != null && !keyword.trim().isEmpty();
        boolean hasStatus = status != null && !status.trim().isEmpty() && !"all".equalsIgnoreCase(status.trim());

        String kw = hasKeyword ? keyword.trim() : "";
        String st = hasStatus ? status.trim() : "";

        if (hasKeyword && hasStatus) {
            return orderRepository.searchByKeywordAndStatus(kw, st);
        } else if (hasKeyword) {
            return orderRepository.searchByKeyword(kw);
        } else if (hasStatus) {
            return orderRepository.findByStatusCurrentStatusIgnoreCase(st);
        } else {
            return orderRepository.findAll();
        }
    }

    @Data
    public static class RateCalculationResult {
        private String serviceType;
        private double actualWeight;
        private double volumetricWeight;
        private int billedWeight;
        private double totalPrice;

        public RateCalculationResult(String serviceType, double actualWeight, double volumetricWeight, int billedWeight, double totalPrice) {
            this.serviceType = serviceType;
            this.actualWeight = actualWeight;
            this.volumetricWeight = volumetricWeight;
            this.billedWeight = billedWeight;
            this.totalPrice = totalPrice;
        }
    }

    // Volumetric weight = L x W x H / 6000; the larger weight is billed, rounded up.
    public RateCalculationResult calculateRate(String serviceType, double weight, int length, int width, int height) {
        double rawVolumetric = (length * width * height) / 6000.0;
        double volumetricWeight = Math.round(rawVolumetric * 100.0) / 100.0;
        double maxWeight = Math.max(weight, volumetricWeight);
        int billedWeight = (int) Math.ceil(maxWeight);

        double totalPrice;
        if (billedWeight <= 1) {
            totalPrice = 22.0;
        } else if (billedWeight <= 3) {
            totalPrice = 28.0;
        } else if (billedWeight <= 5) {
            totalPrice = 34.0;
        } else {
            double excessWeight = billedWeight - 5.0;
            double units = Math.ceil(excessWeight / 0.5);
            totalPrice = 34.0 + (units * 3.0);
        }

        if ("express".equalsIgnoreCase(serviceType)) {
            totalPrice += 20.0;
        }

        return new RateCalculationResult(serviceType, weight, volumetricWeight, billedWeight, totalPrice);
    }

    // Customers are checked against users, staff and admin against officers.
    public boolean authenticate(String role, String email, String password) {
        if ("customer".equalsIgnoreCase(role)) {
            return userRepository.findByEmail(email)
                    .map(user -> String.valueOf(user.getPassword()).equals(password))
                    .orElse(false);
        } else if ("staff".equalsIgnoreCase(role) || "admin".equalsIgnoreCase(role)) {
            return officerRepository.findByEmail(email)
                    .map(officer -> String.valueOf(officer.getPassword()).equals(password))
                    .orElse(false);
        }
        return false;
    }

    // Check for a duplicate e-mail before saving the account.
    public boolean registerCustomer(String name, String email, String phone, String password) {
        if (userRepository.findByEmail(email).isPresent()) {
            return false;
        }

        com.group_project.swiftroute.model.User newUser = new com.group_project.swiftroute.model.User();
        long count = userRepository.count();
        newUser.setUserId(String.format("USR%04d", count + 1));
        newUser.setName(name);
        newUser.setEmail(email);
        newUser.setPhone(phone.trim());
        newUser.setPassword(password);
        newUser.setRole("customer");

        Date now = new Date();
        newUser.setCreatedAt(now);
        newUser.setLatestUpdate(now);

        userRepository.save(newUser);
        return true;
    }

    // Update the status, add a timeline event, then notify the order owner.
    public boolean updateOrderStatus(String trackingId, String newStatus, String note, String officerUserId) {
        Order order = getOrderByTrackingId(trackingId);
        if (order == null) {
            return false;
        }

        if (order.getStatus() == null) {
            order.setStatus(new Order.StatusInfo());
        }
        order.getStatus().setCurrent_status(newStatus);

        List<Order.EventInfo> events = order.getEvent();
        if (events == null) {
            events = new java.util.ArrayList<>();
            order.setEvent(events);
        }

        boolean found = false;
        for (Order.EventInfo event : events) {
            if (event.getStatus() != null && event.getStatus().equalsIgnoreCase(newStatus.toLowerCase().replace(" ", "_"))) {
                event.setCreated_at(new Date());
                event.setUpdated_by(officerUserId);
                if (note != null && !note.trim().isEmpty()) {
                    event.setNote(note.trim());
                }
                found = true;
                break;
            }
        }

        if (!found) {
            Order.EventInfo newEvent = new Order.EventInfo();
            newEvent.setStatus(newStatus.toLowerCase().replace(" ", "_"));
            newEvent.setCreated_at(new Date());
            newEvent.setUpdated_by(officerUserId);
            newEvent.setNote(note != null ? note.trim() : "");
            events.add(newEvent);
        }

        orderRepository.save(order);
        return true;
    }

    public List<AccountDTO> getAllAccounts(String roleFilter) {
        List<AccountDTO> list = new java.util.ArrayList<>();

        boolean fetchCustomer = roleFilter == null || "all".equalsIgnoreCase(roleFilter) || "customer".equalsIgnoreCase(roleFilter);
        boolean fetchStaff = roleFilter == null || "all".equalsIgnoreCase(roleFilter) || "staff".equalsIgnoreCase(roleFilter);
        boolean fetchAdmin = roleFilter == null || "all".equalsIgnoreCase(roleFilter) || "admin".equalsIgnoreCase(roleFilter);

        if (fetchCustomer) {
            userRepository.findAll().forEach(u -> {
                AccountDTO dto = new AccountDTO();
                dto.setId(u.getId());
                dto.setName(u.getName());
                dto.setEmail(u.getEmail());
                dto.setPhone(u.getPhone());
                dto.setRole("customer");
                dto.setPassword(u.getPassword());
                list.add(dto);
            });
        }

        if (fetchStaff || fetchAdmin) {
            officerRepository.findAll().forEach(o -> {
                if ("all".equalsIgnoreCase(roleFilter) || roleFilter == null || (o.getRole() != null && o.getRole().equalsIgnoreCase(roleFilter))) {
                    AccountDTO dto = new AccountDTO();
                    dto.setId(o.getId());
                    dto.setName(o.getName());
                    dto.setEmail(o.getEmail());
                    dto.setPhone(o.getPhone());
                    dto.setRole(o.getRole());
                    dto.setPassword(o.getPassword());
                    list.add(dto);
                }
            });
        }

        return list;
    }

    public boolean createAccount(String name, String email, String phone, String password, String role) {
        Date now = new Date();

        if ("customer".equalsIgnoreCase(role)) {
            return registerCustomer(name, email, phone, password);
        }

        if (officerRepository.findByEmail(email).isPresent()) {
            return false;
        }
        com.group_project.swiftroute.model.Officer officer = new com.group_project.swiftroute.model.Officer();
        long count = officerRepository.count();
        officer.setOfficerId(String.format("OFF%04d", count + 1));
        officer.setName(name);
        officer.setEmail(email);
        officer.setPhone(phone);
        officer.setPassword(password);
        officer.setRole(role.toLowerCase());
        officer.setCreatedAt(now);
        officer.setLatestUpdate(now);
        officerRepository.save(officer);
        return true;
    }

    public boolean updateAccount(String id, String name, String email, String phone, String role, String password) {
        Date now = new Date();

        var userOpt = userRepository.findById(id);
        if (userOpt.isPresent()) {
            com.group_project.swiftroute.model.User u = userOpt.get();
            if ("customer".equalsIgnoreCase(role)) {
                u.setName(name);
                u.setEmail(email);
                u.setPhone(phone);
                u.setPassword(password);
                u.setLatestUpdate(now);
                userRepository.save(u);
            } else {
                userRepository.deleteById(id);
                createAccount(name, email, phone, password, role);
            }
            return true;
        }

        var officerOpt = officerRepository.findById(id);
        if (officerOpt.isPresent()) {
            com.group_project.swiftroute.model.Officer o = officerOpt.get();
            if (!"customer".equalsIgnoreCase(role)) {
                o.setName(name);
                o.setEmail(email);
                o.setPhone(phone);
                o.setRole(role.toLowerCase());
                o.setPassword(password);
                o.setLatestUpdate(now);
                officerRepository.save(o);
            } else {
                officerRepository.deleteById(id);
                createAccount(name, email, phone, password, role);
            }
            return true;
        }

        return false;
    }

    public boolean deleteAccount(String id) {
        if (userRepository.existsById(id)) {
            userRepository.deleteById(id);
            return true;
        }
        if (officerRepository.existsById(id)) {
            officerRepository.deleteById(id);
            return true;
        }
        return false;
    }

    @Data
    public static class AccountDTO {
        private String id;
        private String name;
        private String email;
        private String phone;
        private String role;
        private String password;
    }
}
