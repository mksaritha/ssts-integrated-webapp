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
import org.sstamilschool.util.VolunteerAreas;

/**
 * The parent module: {@code /parent/login} and {@code /parent/register}.
 *
 * <p>These are PARENT-facing pages, kept separate from the staff-facing
 * {@code /login} because the data they collect is different in kind. A parent
 * registers a household -- both parents, a shared address, an emergency contact
 * -- and that contact block is written to {@code ssts_families}, not to
 * {@code ssts_users}. Staff and admin accounts have no self-registration at all;
 * a super-admin creates them through {@code /superadmin/users}.
 *
 * <p>The LOGIN still authenticates through Spring Security's single
 * {@code /login} processing URL, because there is exactly one credential store
 * ({@code ssts_users}) and one password encoder. A second authentication endpoint
 * would be a second implementation of the same thing with nothing to gain. What
 * this module owns is the parent-branded VIEW and the parent registration rules.
 * On failure the request is routed back to whichever login page it came from, so a
 * parent never lands on the staff form.
 */
@Controller
public class ParentAuthController {

    /**
     * Marker parameter on the login form. Its only job is to let the failure
     * handler in SecurityConfig send a failed attempt back to THIS page rather
     * than to the staff login.
     */
    static final String PARENT_LOGIN_PARAM = "parentLogin";

    private final ParentRegistrationService registrationService;

    public ParentAuthController(ParentRegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    @GetMapping("/parent/login")
    public String showParentLogin(@RequestParam(required = false) String error,
                                  @RequestParam(required = false) String registered,
                                  @RequestParam(required = false) String reset,
                                  Model model) {
        if (error != null) {
            model.addAttribute("error", "Invalid username or password");
        }
        if (registered != null) {
            model.addAttribute("message", "Your account was created. You can now log in.");
        }
        if (reset != null) {
            model.addAttribute("message", "Your password has been reset. You can now log in.");
        }
        return "parent/login";
    }

    @GetMapping("/parent/register")
    public String showParentRegister(Model model) {
        if (!model.containsAttribute("parentRegisterForm")) {
            model.addAttribute("parentRegisterForm", new RegisterRequest());
        }
        addVolunteerAreas(model);
        return "parent/register";
    }

    /**
     * The volunteering-area options, from {@link VolunteerAreas} rather than
     * hard-coded in the template, so the form cannot offer a value the service
     * would then reject.
     */
    private void addVolunteerAreas(Model model) {
        model.addAttribute("volunteerAreaOptions", VolunteerAreas.entries());
    }

    @PostMapping("/parent/register")
    public String processParentRegister(@Valid @ModelAttribute("parentRegisterForm") RegisterRequest request,
                                        BindingResult bindingResult, Model model) {
        addVolunteerAreas(model);
        if (bindingResult.hasErrors()) {
            return "parent/register";
        }
        try {
            registrationService.registerParent(request);
            // Straight to the parent login page, which is where this parent now
            // belongs. Never the staff login.
            return "redirect:/parent/login?registered";
        } catch (IllegalArgumentException e) {
            // Expected, actionable rejections: username/email taken, passwords
            // differ, a second parent's email with no name.
            model.addAttribute("error", e.getMessage());
            return "parent/register";
        }
    }
}
