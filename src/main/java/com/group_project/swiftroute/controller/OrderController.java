package com.group_project.swiftroute.controller;

import java.util.List;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.group_project.swiftroute.model.User;
import com.group_project.swiftroute.model.Officer;
import com.group_project.swiftroute.model.Order;
import com.group_project.swiftroute.service.NotificationService;
import com.group_project.swiftroute.service.OrderService;
import com.group_project.swiftroute.repository.*;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;

@Controller
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final OfficerRepository officerRepository;
    private final NotificationService notificationService;

    @GetMapping("/")
    public String index() {
        return "index";
    }

    // Public tracking page; the /track?id=... link can be shared with the receiver.
    @GetMapping("/track")
    public String trackPage(@RequestParam(required = false) String id, Model model) {
        if (id != null && !id.trim().isEmpty()) {
            Order order = orderService.getOrderByTrackingIdOrId(id.trim());
            model.addAttribute("order", order);
            if (order == null) {
                model.addAttribute("error", "No matching package information found. Please check if the information you entered is correct.");
            }
        }
        return "track";
    }

    @PostMapping("/track")
    public String trackPackage(
            @RequestParam(required = false) String trackingId,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String phone,
            Model model) {

        Order order = null;

        if (trackingId != null && !trackingId.trim().isEmpty()) {
            order = orderService.getOrderByTrackingId(trackingId.trim());
        } else if (name != null && phone != null && !name.trim().isEmpty() && !phone.trim().isEmpty()) {
            order = orderService.getOrderByContact(name.trim(), phone.trim());
        }

        model.addAttribute("order", order);

        if (order == null) {
            model.addAttribute("error", "No matching package information found. Please check if the information you entered is correct.");
        }

        return "track";
    }

    @GetMapping("/rates")
    public String ratesPage() {
        return "rates";
    }

    @PostMapping("/rates/calculate")
    public String calculateRate(
            @RequestParam(defaultValue = "standard") String serviceType,
            @RequestParam double weight,
            @RequestParam int length,
            @RequestParam int width,
            @RequestParam int height,
            Model model) {

        OrderService.RateCalculationResult result = orderService.calculateRate(serviceType, weight, length, width, height);
        model.addAttribute("calculationResult", result);
        return "rates";
    }

    @GetMapping("/login")
    public String loginPage() {
        return "login";
    }

    // One login form; the role radio decides whether we check users or officers.
    @PostMapping("/login")
    public String handleLogin(
            @RequestParam String email,
            @RequestParam String password,
            @RequestParam(defaultValue = "customer") String role,
            @RequestParam(required = false) String redirect,
            HttpSession session,
            Model model) {

        boolean authenticated = orderService.authenticate(role, email, password);

        if (!authenticated) {
            model.addAttribute("error", "Invalid email or password.");
            model.addAttribute("role", role);
            return "login";
        }

        if ("staff".equalsIgnoreCase(role) || "admin".equalsIgnoreCase(role)) {
            Officer officer = officerRepository.findByEmail(email).orElse(null);
            if (officer != null) {
                session.setAttribute("loggedInOfficer", officer);
                return "redirect:/staff";
            }
        }

        User user = userRepository.findByEmail(email).orElse(null);
        session.setAttribute("loggedInUser", user);

        if (redirect != null && !redirect.trim().isEmpty()) {
            return "redirect:" + redirect;
        }

        return "redirect:/dashboard";
    }

    // Staff console with optional keyword and status filters.
    @GetMapping("/staff")
    public String staffPage(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            HttpSession session,
            Model model) {

        Officer officer = (Officer) session.getAttribute("loggedInOfficer");
        if (officer == null) {
            return "redirect:/login";
        }

        List<Order> shipments = orderService.getStaffShipments(keyword, status);
        model.addAttribute("officer", officer);
        model.addAttribute("shipments", shipments);
        model.addAttribute("keyword", keyword);
        model.addAttribute("selectedStatus", status != null ? status : "All");
        return "staff";
    }

    @GetMapping("/register")
    public String registerPage() {
        return "register";
    }

    @PostMapping("/register")
    public String handleRegister(
            @RequestParam String name,
            @RequestParam String email,
            @RequestParam String phone,
            @RequestParam String password,
            Model model) {

        boolean success = orderService.registerCustomer(name, email, phone, password);
        if (success) {
            return "redirect:/login?registered=true";
        }
        model.addAttribute("error", "Email is already registered.");
        return "register";
    }

    // Customer home: only the shipments owned by the logged-in user.
    @GetMapping("/dashboard")
    public String dashboardPage(HttpSession session, Model model) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) {
            return "redirect:/login";
        }

        model.addAttribute("user", user);
        List<Order> shipments = orderRepository.findBySenderUserId(user.getUserId());
        model.addAttribute("shipments", shipments);
        return "dashboard";
    }

    @GetMapping("/logout")
    public String logout(HttpSession session) {
        session.invalidate();
        return "redirect:/login";
    }

    @GetMapping("/account")
    public String accountPage(HttpSession session, Model model) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) {
            return "redirect:/login";
        }
        model.addAttribute("user", user);
        return "account";
    }

    @PostMapping("/account/update")
    public String updateAccount(
            @RequestParam String name,
            @RequestParam String email,
            @RequestParam String phone,
            @RequestParam(required = false) String newPassword,
            HttpSession session,
            Model model) {

        User loggedInUser = (User) session.getAttribute("loggedInUser");
        if (loggedInUser == null) {
            return "redirect:/login";
        }

        var userOpt = userRepository.findById(loggedInUser.getId());
        if (userOpt.isPresent()) {
            User user = userOpt.get();
            user.setName(name);
            user.setEmail(email);
            user.setPhone(phone);
            if (newPassword != null && !newPassword.trim().isEmpty()) {
                user.setPassword(newPassword.trim());
            }
            userRepository.save(user);
            session.setAttribute("loggedInUser", user);
            model.addAttribute("user", user);
            model.addAttribute("success", true);
        } else {
            model.addAttribute("error", "User not found.");
        }

        return "account";
    }

    // Fee preview uses the same calculation as the rate page.
    @GetMapping("/ship")
    public String shipNowPage(HttpSession session, Model model) {
        User loggedInUser = (User) session.getAttribute("loggedInUser");
        if (loggedInUser == null) {
            return "redirect:/login?redirect=/ship";
        }
        model.addAttribute("user", loggedInUser);
        return "ship";
    }

    @PostMapping("/ship/create")
    public String createShipment(
            @RequestParam String senderName,
            @RequestParam String senderPhone,
            @RequestParam String senderFlat,
            @RequestParam String senderBuilding,
            @RequestParam String senderStreet,
            @RequestParam String senderDistrict,
            @RequestParam String senderRegion,
            @RequestParam String recipientName,
            @RequestParam String recipientPhone,
            @RequestParam String recipientFlat,
            @RequestParam String recipientBuilding,
            @RequestParam String recipientStreet,
            @RequestParam String recipientDistrict,
            @RequestParam String recipientRegion,
            @RequestParam double weight,
            @RequestParam String serviceType,
            @RequestParam int length,
            @RequestParam int width,
            @RequestParam int height,
            @RequestParam(required = false) String note,
            HttpSession session,
            Model model) {

        User loggedInUser = (User) session.getAttribute("loggedInUser");
        if (loggedInUser == null) {
            return "redirect:/login?redirect=/ship";
        }

        OrderService.RateCalculationResult rateResult =
            orderService.calculateRate(serviceType, weight, length, width, height);

        Order order = new Order();

        String dateStr = new java.text.SimpleDateFormat("yyyyMMdd").format(new java.util.Date());
        String prefix = "LMS" + dateStr;
        long todayCount = orderRepository.countByTrackingIdStartingWith(prefix);
        long sequenceNumber = todayCount + 1;

        order.setTrackingId(String.format("LMS%s%04d", dateStr, sequenceNumber));
        order.setOrderId(String.format("ORD%s%04d", dateStr, sequenceNumber));

        Order.Sender sender = new Order.Sender();
        sender.setUserId(loggedInUser.getUserId());
        sender.setName(senderName);
        sender.setPhone(senderPhone);

        Order.Address sAddr = new Order.Address();
        sAddr.setFlat(senderFlat);
        sAddr.setBuilding(senderBuilding);
        sAddr.setStreet(senderStreet);
        sAddr.setDistrict(senderDistrict);
        sAddr.setRegion(senderRegion);
        sender.setAddress(sAddr);
        order.setSender(sender);

        Order.Recipient recipient = new Order.Recipient();
        recipient.setName(recipientName);
        recipient.setPhone(recipientPhone);

        Order.Address rAddr = new Order.Address();
        rAddr.setFlat(recipientFlat);
        rAddr.setBuilding(recipientBuilding);
        rAddr.setStreet(recipientStreet);
        rAddr.setDistrict(recipientDistrict);
        rAddr.setRegion(recipientRegion);
        recipient.setAddress(rAddr);
        order.setRecipient(recipient);

        Order.PackageInfo pkg = new Order.PackageInfo();
        pkg.setService_type(serviceType);
        pkg.setWeight_kg(weight);

        Order.Dimensions dims = new Order.Dimensions();
        dims.setLength(length);
        dims.setWidth(width);
        dims.setHeight(height);
        pkg.setDimensions_cm(dims);

        pkg.setVolumetric_kg(rateResult.getVolumetricWeight());
        pkg.setChargeable_kg(weight > rateResult.getVolumetricWeight() ? weight : rateResult.getVolumetricWeight());
        pkg.setRound_kg(rateResult.getBilledWeight());
        pkg.setTotal_price(rateResult.getTotalPrice());
        order.setPackageDetails(pkg);

        Order.Payment payment = new Order.Payment();
        payment.setPayment_from("sender");
        payment.setStatus("paid");
        order.setPayment(payment);

        Order.StatusInfo status = new Order.StatusInfo();
        status.setCurrent_status("Created");
        order.setStatus(status);

        List<Order.EventInfo> events = new java.util.ArrayList<>();

        Order.EventInfo createdEvent = new Order.EventInfo();
        createdEvent.setStatus("created");
        createdEvent.setNote(note != null && !note.trim().isEmpty() ? note : "Order placed by customer");
        createdEvent.setCreated_at(new java.util.Date());
        createdEvent.setUpdated_by(loggedInUser.getUserId());
        events.add(createdEvent);

        String[] pendingStatuses = {"picked_up", "in_transit", "out_for_delivery", "delivered", "cancelled"};
        for (String st : pendingStatuses) {
            Order.EventInfo pendingEvent = new Order.EventInfo();
            pendingEvent.setStatus(st);
            pendingEvent.setNote("");
            pendingEvent.setCreated_at("");
            pendingEvent.setUpdated_by("");
            events.add(pendingEvent);
        }

        order.setEvent(events);
        orderRepository.save(order);
        return "redirect:/dashboard";
    }

    @GetMapping("/staff/detail/{trackingId}")
    public String staffOrderDetail(@PathVariable String trackingId, HttpSession session, Model model) {
        Officer officer = (Officer) session.getAttribute("loggedInOfficer");
        if (officer == null) {
            return "redirect:/login";
        }

        Order order = orderService.getOrderByTrackingId(trackingId);
        if (order == null) {
            return "redirect:/staff";
        }

        model.addAttribute("officer", officer);
        model.addAttribute("order", order);
        return "staff-detail";
    }

    // A status change also appends a timeline event and raises an alert.
    @PostMapping("/staff/update-status")
    public String updateShipmentStatus(
            @RequestParam String trackingId,
            @RequestParam String newStatus,
            @RequestParam(required = false) String note,
            HttpSession session) {

        Officer officer = (Officer) session.getAttribute("loggedInOfficer");
        if (officer == null) {
            return "redirect:/login";
        }

        orderService.updateOrderStatus(trackingId, newStatus, note, officer.getOfficerId());

        Order updated = orderService.getOrderByTrackingId(trackingId);
        if (updated != null) {
            notificationService.notifyStatusChange(updated, newStatus);
        }

        return "redirect:/staff/detail/" + trackingId;
    }

    // Admin only; other staff accounts are redirected.
    @GetMapping("/accounts")
    public String accountsPage(@RequestParam(required = false, defaultValue = "All") String role, HttpSession session, Model model) {
        Officer officer = (Officer) session.getAttribute("loggedInOfficer");
        if (officer == null || !"admin".equalsIgnoreCase(officer.getRole())) {
            return "redirect:/staff";
        }

        List<OrderService.AccountDTO> accounts = orderService.getAllAccounts(role);
        model.addAttribute("officer", officer);
        model.addAttribute("accounts", accounts);
        model.addAttribute("selectedRole", role);
        return "accounts";
    }

    @PostMapping("/accounts/create")
    public String createAccount(
            @RequestParam String name,
            @RequestParam String email,
            @RequestParam String phone,
            @RequestParam String password,
            @RequestParam String role,
            HttpSession session) {

        Officer officer = (Officer) session.getAttribute("loggedInOfficer");
        if (officer != null && "admin".equalsIgnoreCase(officer.getRole())) {
            orderService.createAccount(name, email, phone, password, role);
        }
        return "redirect:/accounts";
    }

    @PostMapping("/accounts/update")
    public String updateAccount(
            @RequestParam String id,
            @RequestParam String name,
            @RequestParam String email,
            @RequestParam String phone,
            @RequestParam String role,
            @RequestParam String password,
            HttpSession session) {

        Officer officer = (Officer) session.getAttribute("loggedInOfficer");
        if (officer != null && "admin".equalsIgnoreCase(officer.getRole())) {
            orderService.updateAccount(id, name, email, phone, role, password);
        }
        return "redirect:/accounts";
    }

    @PostMapping("/accounts/delete")
    public String deleteAccount(@RequestParam String id, HttpSession session) {
        Officer officer = (Officer) session.getAttribute("loggedInOfficer");
        if (officer != null && "admin".equalsIgnoreCase(officer.getRole())) {
            orderService.deleteAccount(id);
        }
        return "redirect:/accounts";
    }
}
