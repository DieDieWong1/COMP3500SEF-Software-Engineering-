package com.group_project.swiftroute.controller;

import com.group_project.swiftroute.model.Officer;
import com.group_project.swiftroute.model.User;
import com.group_project.swiftroute.service.NotificationService;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

// Message alert REST endpoints used by the bell widget.
@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationRestController {

    private final NotificationService notificationService;

    // Alerts belong to customers, so staff sessions are rejected here.
    private User currentUser(HttpSession s) {
        User u = (User) s.getAttribute("loggedInUser");
        if (u == null) throw new SecurityException("Please sign in first.");
        return u;
    }

    // Newest alerts first; the bell panel only shows the first few.
    @GetMapping("/list")
    public Map<String, Object> list(HttpSession s) {
        User u = currentUser(s);
        return Map.of("notifications", notificationService.list(u.getUserId()));
    }

    // Unread count for the bell badge.
    @GetMapping("/unread")
    public Map<String, Object> unread(HttpSession s) {
        return Map.of("unread", notificationService.unread(currentUser(s).getUserId()));
    }

    // Mark one alert as read.
    @PostMapping("/read")
    public Map<String, Object> read(@RequestBody Map<String, Object> body, HttpSession s) {
        notificationService.markRead(
                currentUser(s).getUserId(),
                String.valueOf(body.get("id"))
        );
        return Map.of("ok", true);
    }

    // Mark every alert as read.
    @PostMapping("/read-all")
    public Map<String, Object> readAll(HttpSession s) {
        notificationService.markAllRead(currentUser(s).getUserId());
        return Map.of("ok", true);
    }

    // Staff only: send a delay notice for one shipment.
    @PostMapping("/delay")
    public Map<String, Object> delay(@RequestBody Map<String, Object> body, HttpSession s) {
        Officer o = (Officer) s.getAttribute("loggedInOfficer");
        if (o == null) throw new SecurityException("Only staff can send delay notices.");
        var n = notificationService.delay(String.valueOf(body.get("shipment_id")));
        return Map.of("ok", true, "notificationId", n.getId());
    }

    // JSON errors for the bell widget.
    @ExceptionHandler(SecurityException.class)
    public ResponseEntity<Map<String, Object>> deny(SecurityException e) {
        return ResponseEntity.status(403).body(Map.of("ok", false, "error", e.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> bad(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("ok", false, "error", e.getMessage()));
    }
}
