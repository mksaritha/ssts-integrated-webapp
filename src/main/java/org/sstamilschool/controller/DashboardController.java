package org.sstamilschool.controller;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import org.sstamilschool.model.SstsUser;
import org.sstamilschool.repository.SstsUserRepository;

@Controller
public class DashboardController {

    private final SstsUserRepository userRepository;

    public DashboardController(SstsUserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @GetMapping("/dashboard")
    public String dashboard(Model model) {
        var principal = (SstsUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        // The principal was loaded ONCE, at login, so it is a snapshot: anything the
        // user changes during the session -- their volunteering answer on
        // /parent/volunteering, a name an admin corrected -- would not show up here
        // until they logged in again. Re-read the row so the dashboard cannot
        // contradict what the user just saved. The id still comes from the
        // principal, so this can only ever re-read the caller's own account, and
        // the principal is the fallback if the row has since been deleted.
        var user = userRepository.findById(principal.getId()).orElse(principal);
        model.addAttribute("user", user);
        model.addAttribute("userType", user.getUserType());
        // isSuperAdmin is NOT set here: CommonModelAdvice supplies it (along with
        // currentUser / isAuthenticated / currentPath) to every view, which is what
        // lets the shared nav fragment render on non-dashboard pages too. It is
        // derived from the ROLE (the existing ssts_roles row named 'super_admin'),
        // never from userType -- userType is routing-only, per AGENTS.md.

        return switch (user.getUserType().toLowerCase()) {
            case "admin", "staff" -> "admin/dashboard";
            case "volunteer" -> "volunteer/dashboard";
            default -> "parent/dashboard";
        };
    }
}