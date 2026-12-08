package com.group_project.swiftroute.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.group_project.swiftroute.model.Officer;
import com.group_project.swiftroute.model.User;
import com.group_project.swiftroute.service.ChatService;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;

// Chat box REST endpoints used by the chat widget.
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatRestController {

    private final ChatService chatService;

    // Read the logged-in participant from the session, or reject the call.
    private ChatService.Participant current(HttpSession s) {
        User u = (User) s.getAttribute("loggedInUser");
        if (u != null) {
            return new ChatService.Participant(u.getUserId(), u.getName(), "customer");
        }

        Officer o = (Officer) s.getAttribute("loggedInOfficer");
        if (o != null) {
            return new ChatService.Participant(o.getOfficerId(), o.getName(), o.getRole());
        }

        throw new SecurityException("Please sign in first.");
    }

    // All chat endpoints read the current user from the session.
    @GetMapping("/contacts")
    public Map<String, Object> contacts(HttpSession s) {
        var me = current(s);
        return Map.of("contacts", chatService.contacts(me.id(), me.role()));
    }

    // Open (or create) the thread with one contact and return its history.
    @PostMapping("/open")
    public Map<String, Object> open(@RequestBody Map<String, Object> body, HttpSession s) {
        var me = current(s);
        return chatService.open(me.id(), me.name(), me.role(),
                String.valueOf(body.get("with")));
    }

    // Send one message to one contact.
    @PostMapping("/send")
    public Map<String, Object> send(@RequestBody Map<String, Object> body, HttpSession s) {
        var me = current(s);
        return chatService.send(me.id(), me.name(), me.role(),
                String.valueOf(body.get("to")),
                String.valueOf(body.get("body")));
    }

    // Widget polling: pass after_id to get only new messages.
    @GetMapping("/poll")
    public Map<String, Object> poll(@RequestParam("conversation_id") String conversationId,
                                    @RequestParam(value = "after_id", required = false) String afterId,
                                    HttpSession s) {
        var me = current(s);
        return chatService.poll(me.id(), conversationId, afterId);
    }

    // The widget tells us the newest message it has shown.
    @PostMapping("/read")
    public Map<String, Object> read(@RequestBody Map<String, Object> body, HttpSession s) {
        var me = current(s);
        chatService.markRead(
                String.valueOf(body.get("conversation_id")),
                me.id(),
                body.get("last_message_id") == null
                        ? null
                        : String.valueOf(body.get("last_message_id"))
        );
        return Map.of("ok", true);
    }

    // Badge count for the floating chat button.
    @GetMapping("/unread")
    public Map<String, Object> unread(HttpSession s) {
        var me = current(s);
        return Map.of("unread", chatService.unread(me.id()));
    }

    // Staff only: hand the client over to another officer.
    @PostMapping("/transfer")
    public Map<String, Object> transfer(@RequestBody Map<String, Object> body, HttpSession s) {
        var me = current(s);
        if (!"staff".equals(me.role()) && !"admin".equals(me.role())) {
            throw new SecurityException("Only staff can transfer chats.");
        }
        return chatService.transfer(
                me.id(),
                me.name(),
                String.valueOf(body.get("conversation_id")),
                String.valueOf(body.get("to_user_id")),
                body.get("note") == null ? "" : String.valueOf(body.get("note"))
        );
    }

    // Turn service exceptions into the JSON errors the widget expects.
    @ExceptionHandler(SecurityException.class)
    public ResponseEntity<Map<String, Object>> deny(SecurityException e) {
        return ResponseEntity.status(403).body(Map.of("ok", false, "error", e.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> bad(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("ok", false, "error", e.getMessage()));
    }
}
