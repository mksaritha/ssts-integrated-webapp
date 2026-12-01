package org.sstamilschool.controller;

import java.math.BigDecimal;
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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import org.sstamilschool.model.SstsHonorRollRule;
import org.sstamilschool.service.HonorRollRuleService;

/**
 * Super-admin CRUD for the ssts_honor_roll_rules table, under the /superadmin/**
 * URL space. Protected by SecurityConfig's
 * .requestMatchers("/superadmin/**").hasRole("SUPER_ADMIN") and @PreAuthorize
 * here as defense in depth -- the same pattern the roles, calendar, team,
 * gallery and announcement modules use.
 *
 * <p>A rule IS its thresholds, so there is no aggregate to keep in sync and no
 * stored total that could go stale. This module deliberately has no @CacheEvict,
 * because HonorRollRuleService is uncached: a stale threshold would silently
 * mis-award an honor, which is a correctness problem rather than a slow page.
 *
 * <p>Update loads the existing row and copies the mutable fields onto it rather
 * than trusting the bound entity. The @InitBinder deny-list removes id, so the
 * bound form object has no identity; saving it directly would either insert a
 * duplicate (id null) or, if id were allowed through, retarget someone else's
 * row with a crafted POST.
 */
@Controller
@RequestMapping("/superadmin/honor-roll-rules")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class HonorRollRuleAdminController {

    /** name is character varying(100) in the schema. */
    private static final int NAME_MAX_LENGTH = 100;
    /** chk_ssts_honor_roll_rules_min_gpa bounds this to 0..5.0. */
    private static final BigDecimal GPA_MIN = new BigDecimal("0");
    private static final BigDecimal GPA_MAX = new BigDecimal("5.0");
    /** chk_ssts_honor_roll_rules_min_grade bounds the nullable percentage to 0..100. */
    private static final BigDecimal PERCENT_MIN = new BigDecimal("0");
    private static final BigDecimal PERCENT_MAX = new BigDecimal("100");

    private static final String CONSTRAINT_HINT =
            "Those honor roll thresholds were rejected by the database. The name must not be blank, "
                    + "the minimum GPA must be between 0 and 5, and the minimum grade percentage "
                    + "between 0 and 100.";

    private final HonorRollRuleService honorRollRuleService;

    public HonorRollRuleAdminController(HonorRollRuleService honorRollRuleService) {
        this.honorRollRuleService = honorRollRuleService;
    }

    /**
     * Mass-assignment deny-list. The form object is the bound SstsHonorRollRule
     * entity, so without this a client can post any of these and have it bound
     * even though the form never renders them. They are all server-managed:
     * createdAt/updatedAt are @PrePersist/@PreUpdate, and id is the identity the
     * update handler re-reads from the path.
     */
    @InitBinder("rule")
    void denyImmutableFields(WebDataBinder binder) {
        binder.setDisallowedFields("id", "createdAt", "updatedAt");
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("rules", honorRollRuleService.findAll());
        return "superadmin/honor-roll-rules/list";
    }

    @GetMapping("/new")
    public String newRule(Model model) {
        // A fresh entity already carries the schema defaults (unweighted, active),
        // so the form's empty case is also a valid rule once a name and a minimum
        // GPA are filled in.
        model.addAttribute("rule", new SstsHonorRollRule());
        return "superadmin/honor-roll-rules/form";
    }

    @PostMapping
    public String create(@ModelAttribute("rule") SstsHonorRollRule rule,
                         RedirectAttributes redirect) {
        String error = validate(rule);
        if (error != null) {
            redirect.addFlashAttribute("error", error);
            return "redirect:/superadmin/honor-roll-rules/new";
        }
        try {
            honorRollRuleService.save(rule);
        } catch (DataIntegrityViolationException e) {
            // The CHECKs are the real guarantee (validate() does not check
            // constraints), so a crafted POST that slips past the controller-side
            // guards would otherwise be a bare 500.
            redirect.addFlashAttribute("error", CONSTRAINT_HINT);
            return "redirect:/superadmin/honor-roll-rules/new";
        }
        redirect.addFlashAttribute("message", "Honor roll rule created.");
        return "redirect:/superadmin/honor-roll-rules";
    }

    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model) {
        return honorRollRuleService.findById(id)
                .map(rule -> {
                    model.addAttribute("rule", rule);
                    return "superadmin/honor-roll-rules/form";
                })
                // A missing row is "not found", not a 404: the same convention
                // every other module in this space uses.
                .orElseGet(() -> "redirect:/superadmin/honor-roll-rules");
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @ModelAttribute("rule") SstsHonorRollRule form,
                         RedirectAttributes redirect) {
        String error = validate(form);
        if (error != null) {
            redirect.addFlashAttribute("error", error);
            return "redirect:/superadmin/honor-roll-rules/" + id + "/edit";
        }
        SstsHonorRollRule existing = honorRollRuleService.findById(id).orElse(null);
        if (existing == null) {
            redirect.addFlashAttribute("error", "Honor roll rule not found.");
            return "redirect:/superadmin/honor-roll-rules";
        }
        copyMutableFields(form, existing);
        try {
            honorRollRuleService.save(existing);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error", CONSTRAINT_HINT);
            return "redirect:/superadmin/honor-roll-rules/" + id + "/edit";
        }
        redirect.addFlashAttribute("message", "Honor roll rule updated.");
        return "redirect:/superadmin/honor-roll-rules";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        // HonorRollRuleService.deleteById is a void passthrough to the repository,
        // so "not found" can only be told apart by reading the row first. The
        // repository remains the authority on whether the DELETE happened.
        if (honorRollRuleService.findById(id).isEmpty()) {
            redirect.addFlashAttribute("error", "Honor roll rule not found.");
            return "redirect:/superadmin/honor-roll-rules";
        }
        try {
            honorRollRuleService.deleteById(id);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "That honor roll rule is still referenced. Deactivate it instead of deleting it.");
            return "redirect:/superadmin/honor-roll-rules";
        }
        redirect.addFlashAttribute("message", "Honor roll rule deleted.");
        return "redirect:/superadmin/honor-roll-rules";
    }

    /**
     * The same rules the three CHECKs enforce, checked here so a bad value is a
     * readable message rather than a 500. An unchecked checkbox is simply absent
     * from the POST, so the two booleans need no validation.
     */
    private String validate(SstsHonorRollRule rule) {
        List<String> missing = new ArrayList<>();
        if (rule.getName() == null || rule.getName().isBlank()) {
            missing.add("Name");
        }
        if (rule.getMinGpa() == null) {
            missing.add("Minimum GPA");
        }
        if (!missing.isEmpty()) {
            return String.join(" and ", missing) + " must be filled in.";
        }
        if (rule.getName().length() > NAME_MAX_LENGTH) {
            return "Name cannot be longer than " + NAME_MAX_LENGTH + " characters.";
        }
        if (rule.getMinGpa().compareTo(GPA_MIN) < 0 || rule.getMinGpa().compareTo(GPA_MAX) > 0) {
            return "Minimum GPA must be between 0 and 5.";
        }
        if (rule.getMinGradePercentage() != null
                && (rule.getMinGradePercentage().compareTo(PERCENT_MIN) < 0
                        || rule.getMinGradePercentage().compareTo(PERCENT_MAX) > 0)) {
            return "Minimum grade percentage must be between 0 and 100.";
        }
        return null;
    }

    /**
     * The single copy of the mutable field list, used by update only. Create
     * binds straight onto a brand-new entity whose id was denied by the binder,
     * so there is nothing to copy. Never add a second copy of this list.
     */
    private void copyMutableFields(SstsHonorRollRule form, SstsHonorRollRule target) {
        target.setName(form.getName());
        target.setMinGpa(form.getMinGpa());
        target.setMinGradePercentage(form.getMinGradePercentage());
        target.setIsWeighted(form.isIsWeighted());
        target.setIsActive(form.isIsActive());
    }
}
