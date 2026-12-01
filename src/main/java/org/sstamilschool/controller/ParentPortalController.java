package org.sstamilschool.controller;

import java.util.List;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import org.sstamilschool.model.SstsUser;
import org.sstamilschool.service.ParentVolunteeringService;
import org.sstamilschool.util.VolunteerAreas;

/**
 * A parent's self-service page for their own volunteering interest.
 *
 * <p>Scoped to PARENTS deliberately. A staff or admin account reaches this URL, they
 * are redirected to their own dashboard rather than shown a page about volunteering
 * -- the same routing rule {@link DashboardController} applies. Staff volunteering
 * is managed through {@code /superadmin/team} and {@code /superadmin/users}, not here.
 *
 * <p>The account being edited is resolved from the authentication principal, never
 * from the request. There is intentionally no {@code id} parameter to tamper with.
 */
@Controller
public class ParentPortalController {

    private final ParentVolunteeringService volunteeringService;

    public ParentPortalController(ParentVolunteeringService volunteeringService) {
        this.volunteeringService = volunteeringService;
    }

    @GetMapping("/parent/volunteering")
    public String show(Model model) {
        SstsUser principal = currentUser();
        if (principal == null) {
            return "redirect:/login";
        }
        // Re-read the row rather than rendering the principal. The principal was
        // loaded ONCE at login, so after this page's own POST the session copy is
        // stale by definition -- the redirect following a save would show the answer
        // the parent just replaced. The ID still comes from the principal, so this
        // can only ever re-read the caller's own account.
        SstsUser fresh = volunteeringService.findForUser(principal.getId());
        SstsUser user = fresh != null ? fresh : principal;
        // The guard reads the ROW, not the principal, so an account whose userType
        // changed mid-session cannot keep using this page until it logs in again.
        if (!isParent(user)) {
            // Not an error: the link only exists on the parent dashboard, so this is
            // a parent who is not one any more, or someone typing a URL. Either way
            // their own dashboard is where they belong.
            return "redirect:/dashboard";
        }
        addModel(model, user);
        return "parent/volunteering";
    }

    @PostMapping("/parent/volunteering")
    public String save(@RequestParam(name = "wantsToVolunteer", required = false) String wantsToVolunteer,
                       @RequestParam(name = "volunteerAreas", required = false) List<String> volunteerAreas,
                       RedirectAttributes redirect) {
        SstsUser user = currentUser();
        if (user == null) {
            return "redirect:/login";
        }
        if (!isParent(user)) {
            return "redirect:/dashboard";
        }

        // An unchecked checkbox is simply ABSENT from the POST, so the absent case is
        // the normal "off" answer rather than an error. Spring hands back null rather
        // than an empty list when every box is unticked, so normalise it here: the
        // service then never has to decide what a missing list means.
        boolean wants = wantsToVolunteer != null && !wantsToVolunteer.isBlank();
        List<String> areas = volunteerAreas == null ? List.of() : volunteerAreas;

        try {
            volunteeringService.updateVolunteering(user.getId(), wants, areas);
            redirect.addFlashAttribute("message", wants
                    ? "Thank you! We will be in touch about volunteering."
                    : "Your volunteering answer has been cleared.");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        } catch (IllegalStateException e) {
            redirect.addFlashAttribute("error", "Your account could not be updated. Please contact the school.");
        }
        return "redirect:/parent/volunteering";
    }

    private void addModel(Model model, SstsUser user) {
        model.addAttribute("user", user);
        model.addAttribute("volunteerAreaOptions", VolunteerAreas.entries());
        model.addAttribute("selectedAreas", VolunteerAreas.selected(user.getVolunteerAreas()));
    }

    /** The authenticated principal, exactly as DashboardController resolves it. */
    private SstsUser currentUser() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof SstsUser user)) {
            return null;
        }
        return user;
    }

    private boolean isParent(SstsUser user) {
        return user.getUserType() != null && "parent".equalsIgnoreCase(user.getUserType());
    }
}