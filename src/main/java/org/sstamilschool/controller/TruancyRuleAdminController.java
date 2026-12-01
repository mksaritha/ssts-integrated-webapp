package org.sstamilschool.controller;

import java.util.ArrayList;
import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import org.sstamilschool.model.SstsTruancyRule;
import org.sstamilschool.service.TruancyRuleService;

/**
 * Super-admin CRUD for the ssts_truancy_rules table, under the /superadmin/**
 * URL space. Protected by SecurityConfig's
 * .requestMatchers("/superadmin/**").hasRole("SUPER_ADMIN") and @PreAuthorize
 * here as defense in depth -- the same pattern the roles, calendar, team,
 * gallery and announcement modules use.
 *
 * <p>The four numbers on a rule ARE the rule (age range, unexcused-day count
 * and the window it is measured over), so there is nothing to aggregate and no
 * stored total that could go stale: this module deliberately has no
 * @CacheEvict, because TruancyRuleService is uncached. A stale threshold would
 * silently mis-flag students, which is a correctness problem rather than a slow
 * page.
 *
 * <p>Update loads the existing row and copies the mutable fields onto it rather
 * than trusting the bound entity. The @InitBinder deny-list removes id, so the
 * bound form object has no identity; saving it would either insert a duplicate
 * (id null) or, if id were allowed through, retarget someone else's row with a
 * crafted POST.
 */
@Controller
@RequestMapping("/superadmin/truancy-rules")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class TruancyRuleAdminController {

    private static final String CHECK_VIOLATION_MESSAGE =
            "Those truancy thresholds were rejected by the database. Ages must be "
                    + "non-negative with max age above min age, and both thresholds at least 1 day.";

    private final TruancyRuleService truancyRuleService;

    public TruancyRuleAdminController(TruancyRuleService truancyRuleService) {
        this.truancyRuleService = truancyRuleService;
    }

    /**
     * Mass-assignment deny-list. The form object is the bound SstsTruancyRule
     * entity, so without this a client can post any of these and have it bound
     * even though the form never renders them. They are all server-managed:
     * createdAt/updatedAt are @PrePersist/@PreUpdate, and id is the identity
     * the update handler re-reads from the path.
     */
    @InitBinder("rule")
    void denyImmutableFields(WebDataBinder binder) {
        binder.setDisallowedFields("id", "createdAt", "updatedAt");
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("rules", truancyRuleService.findAll());
        return "superadmin/truancy-rules/list";
    }

    @GetMapping("/new")
    public String newRule(Model model) {
        // A fresh entity already carries the schema defaults (ages 6-16, 10
        // unexcused days in a 30-day window, notifications and active on), so
        // the form's empty case is also a valid rule.
        model.addAttribute("rule", new SstsTruancyRule());
        return "superadmin/truancy-rules/form";
    }

    @PostMapping
    public String create(@ModelAttribute("rule") SstsTruancyRule rule,
                         @RequestParam(name = "notificationEnabled", defaultValue = "false")
                         boolean notificationEnabled,
                         @RequestParam(name = "isActive", defaultValue = "false") boolean isActive,
                         RedirectAttributes redirect) {
        rule.setNotificationEnabled(notificationEnabled);
        rule.setIsActive(isActive);
        String error = validate(rule);
        if (error != null) {
            redirect.addFlashAttribute("error", error);
            return "redirect:/superadmin/truancy-rules/new";
        }
        try {
            truancyRuleService.save(rule);
        } catch (DataIntegrityViolationException e) {
            // The four CHECKs are the real guarantee (validate() does not check
            // constraints), so a crafted POST that slips past the controller-side
            // guards would otherwise be a bare 500.
            redirect.addFlashAttribute("error", CHECK_VIOLATION_MESSAGE);
            return "redirect:/superadmin/truancy-rules/new";
        }
        redirect.addFlashAttribute("message", "Truancy rule created.");
        return "redirect:/superadmin/truancy-rules";
    }

    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model) {
        return truancyRuleService.findById(id)
                .map(rule -> {
                    model.addAttribute("rule", rule);
                    return "superadmin/truancy-rules/form";
                })
                // A missing row is "not found", not a 404: the same convention
                // every other module in this space uses.
                .orElseGet(() -> "redirect:/superadmin/truancy-rules");
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @ModelAttribute("rule") SstsTruancyRule form,
                         @RequestParam(name = "notificationEnabled", defaultValue = "false")
                         boolean notificationEnabled,
                         @RequestParam(name = "isActive", defaultValue = "false") boolean isActive,
                         RedirectAttributes redirect) {
        form.setNotificationEnabled(notificationEnabled);
        form.setIsActive(isActive);
        String error = validate(form);
        if (error != null) {
            redirect.addFlashAttribute("error", error);
            return "redirect:/superadmin/truancy-rules/" + id + "/edit";
        }
        SstsTruancyRule existing = truancyRuleService.findById(id).orElse(null);
        if (existing == null) {
            redirect.addFlashAttribute("error", "Truancy rule not found.");
            return "redirect:/superadmin/truancy-rules";
        }
        copyMutableFields(form, existing);
        try {
            truancyRuleService.save(existing);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error", CHECK_VIOLATION_MESSAGE);
            return "redirect:/superadmin/truancy-rules/" + id + "/edit";
        }
        redirect.addFlashAttribute("message", "Truancy rule updated.");
        return "redirect:/superadmin/truancy-rules";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        boolean deleted = truancyRuleService.deleteById(id);
        redirect.addFlashAttribute(
                deleted ? "message" : "error",
                deleted ? "Truancy rule deleted." : "Truancy rule not found.");
        return "redirect:/superadmin/truancy-rules";
    }

    /**
     * The same rules the four CHECKs enforce, checked here so a bad value is a
     * readable message rather than a 500.
     *
     * <p>The two booleans need no validation and are NOT read from the bound
     * entity: an unchecked checkbox is simply ABSENT from the POST, and because
     * SstsTruancyRule initialises both fields to true, an absent param would
     * leave the binder's value at true and unticking a box could never save.
     * They therefore arrive as @RequestParam(defaultValue = "false"), which
     * makes the absent case the normal "off" answer.
     *
     * <p>By contrast the four numbers ARE read from the bound entity, where an
     * omitted parameter keeps the entity's schema default rather than arriving
     * null (min 6, max 16, 10 days in a 30-day window) -- a POST carrying none
     * of the four therefore saves the documented default rule. The null guards
     * below are what such a request would hit if those initializers were ever
     * removed.
     */
    private String validate(SstsTruancyRule rule) {
        List<String> missing = new ArrayList<>();
        if (rule.getMinAge() == null) {
            missing.add("Minimum age");
        }
        if (rule.getMaxAge() == null) {
            missing.add("Maximum age");
        }
        if (rule.getThresholdDays() == null) {
            missing.add("Threshold days");
        }
        if (rule.getThresholdPeriodDays() == null) {
            missing.add("Period days");
        }
        if (!missing.isEmpty()) {
            return String.join(", ", missing) + " must be filled in.";
        }
        if (rule.getMinAge() < 0) {
            return "Minimum age cannot be negative.";
        }
        if (rule.getMaxAge() <= rule.getMinAge()) {
            return "Maximum age must be greater than minimum age.";
        }
        if (rule.getThresholdDays() < 1) {
            return "Threshold days must be at least 1.";
        }
        if (rule.getThresholdPeriodDays() < 1) {
            return "Period days must be at least 1.";
        }
        return null;
    }

    /**
     * The single copy of the mutable field list, used by update only. Create
     * binds straight onto a brand-new entity whose id was denied by the binder,
     * so there is nothing to copy. Never add a second copy of this list.
     */
    private void copyMutableFields(SstsTruancyRule form, SstsTruancyRule target) {
        target.setMinAge(form.getMinAge());
        target.setMaxAge(form.getMaxAge());
        target.setThresholdDays(form.getThresholdDays());
        target.setThresholdPeriodDays(form.getThresholdPeriodDays());
        target.setNotificationEnabled(form.isNotificationEnabled());
        target.setIsActive(form.isIsActive());
    }
}