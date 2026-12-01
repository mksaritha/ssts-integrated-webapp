package org.sstamilschool.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import jakarta.validation.Valid;

import org.sstamilschool.dto.RegisterRequest;
import org.sstamilschool.service.ParentRegistrationService;
import org.sstamilschool.service.PasswordResetService;
import org.sstamilschool.service.EmailService;

@Controller
public class LoginController {

    private final ParentRegistrationService parentRegistrationService;
    private final PasswordResetService passwordResetService;
    private final EmailService emailService;

    public LoginController(ParentRegistrationService parentRegistrationService,
                           PasswordResetService passwordResetService,
                           EmailService emailService) {
        this.parentRegistrationService = parentRegistrationService;
        this.passwordResetService = passwordResetService;
        this.emailService = emailService;
    }

    @GetMapping("/login")
    public String showLogin(@RequestParam(required = false) String error,
                            @RequestParam(required = false) String registered,
                            @RequestParam(required = false) String reset, Model model) {
        if (error != null) {
            model.addAttribute("error", "Invalid username or password");
        }
        if (registered != null) {
            model.addAttribute("message", "Your account was created. You can now log in.");
        }
        if (reset != null) {
            model.addAttribute("message", "Your password has been reset. You can now log in.");
        }
        return "login";
    }

    /**
     * Parent registration now lives at {@code /parent/register}
     * ({@link ParentAuthController}). This URL is kept only so an old bookmark or
     * a stale tab still lands somewhere useful -- it redirects rather than
     * rendering a second copy of the form, because two forms would drift.
     */
    @GetMapping("/register")
    public String showRegister() {
        return "redirect:/parent/register";
    }

    /**
     * Delegates to the same service the parent module uses, for a tab that was
     * left open against the old form. New submissions go to
     * {@code /parent/register}.
     */
    @PostMapping("/register")
    public String processRegister(@Valid @ModelAttribute("parentRegisterForm") RegisterRequest request,
                                  BindingResult bindingResult, Model model) {
        if (bindingResult.hasErrors()) {
            return "redirect:/parent/register";
        }
        try {
            parentRegistrationService.registerParent(request);
            return "redirect:/parent/login?registered";
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
            return "parent/register";
        }
    }

    @GetMapping("/forgot-password")
    public String showForgotPassword(@RequestParam(required = false) String sent, Model model) {
        if (sent != null) {
            model.addAttribute("message", "If that account exists, a reset link has been emailed to you.");
        }
        return "forgot-password";
    }

    @PostMapping("/forgot-password")
    public String processForgotPassword(@RequestParam String email) {
        passwordResetService.createTokenForEmail(email)
            .ifPresent(token -> emailService.sendPasswordResetLink(email, token));
        // Always redirect to the same "sent" page to avoid user enumeration.
        return "redirect:/forgot-password?sent";
    }

    @GetMapping("/reset-password")
    public String showResetPassword(@RequestParam String token, Model model) {
        if (passwordResetService.findValidToken(token).isEmpty()) {
            model.addAttribute("error", "That password reset link is invalid, expired, or has already been used.");
            return "reset-password";
        }
        model.addAttribute("token", token);
        return "reset-password";
    }

    @PostMapping("/reset-password")
    public String processResetPassword(@RequestParam String token,
                                       @RequestParam String password,
                                       @RequestParam String confirmPassword,
                                       Model model) {
        if (passwordResetService.findValidToken(token).isEmpty()) {
            model.addAttribute("error", "That password reset link is invalid, expired, or has already been used.");
            return "reset-password";
        }
        if (password == null || !password.equals(confirmPassword)) {
            model.addAttribute("token", token);
            model.addAttribute("error", "Passwords do not match.");
            return "reset-password";
        }
        if (passwordResetService.consumeToken(token, password)) {
            return "redirect:/login?reset";
        }
        model.addAttribute("token", token);
        model.addAttribute("error", "Could not reset your password. Please try again.");
        return "reset-password";
    }
}
