package com.jorabek.finance_tracker.controller;

import com.jorabek.finance_tracker.entity.User;
import com.jorabek.finance_tracker.service.UserService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

@Controller
public class AuthController {

    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }

    @GetMapping("/register")
    public String registerForm(Model model) {
        model.addAttribute("user", new User());
        return "register";
    }

    @PostMapping("/register")
    public String register(@ModelAttribute User user, Model model) {
        String cleanUsername = user.getUsername() != null ? user.getUsername().trim() : "";
        if (cleanUsername.length() < 3) {
            model.addAttribute("error", "Username kamida 3 ta belgidan iborat bo'lishi kerak.");
            return "register";
        }
        if (user.getPassword() == null || user.getPassword().length() < 4) {
            model.addAttribute("error", "Parol kamida 4 ta belgidan iborat bo'lishi kerak.");
            return "register";
        }
        user.setUsername(cleanUsername);
        if (userService.isUsernameTaken(cleanUsername)) {
            model.addAttribute("error", "Bu username allaqachon band. Boshqasini tanlang.");
            return "register";
        }
        userService.registerUser(user);
        return "redirect:/login?success";
    }
}
