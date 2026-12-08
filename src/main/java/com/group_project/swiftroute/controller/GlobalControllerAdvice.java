package com.group_project.swiftroute.controller;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.ui.Model;
import jakarta.servlet.http.HttpSession;
import com.group_project.swiftroute.model.User;
import com.group_project.swiftroute.model.Officer;

@ControllerAdvice
public class GlobalControllerAdvice {

    @ModelAttribute
    // Session info used by the header and the chat widgets.
    public void addGlobalAttributes(HttpSession session, Model model) {
        User user = (User) session.getAttribute("loggedInUser");
        Officer officer = (Officer) session.getAttribute("loggedInOfficer");

        if (user != null) {
            model.addAttribute("user", user);
        }

        if (officer != null) {
            model.addAttribute("officer", officer);
        }

        model.addAttribute("loggedIn", user != null || officer != null);
    }
}
