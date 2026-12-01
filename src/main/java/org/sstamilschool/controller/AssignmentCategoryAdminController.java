package org.sstamilschool.controller;

import java.math.BigDecimal;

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

import org.sstamilschool.model.SstsAssignmentCategory;
import org.sstamilschool.service.AssignmentCategoryService;

/**
 * Super-admin CRUD for the ssts_assignment_categories table, under the
 * /superadmin/** URL space. Protected by SecurityConfig's
 * .requestMatchers("/superadmin/**").hasRole("SUPER_ADMIN") and @PreAuthorize
 * here as defense in depth -- the same pattern the roles, calendar, team,
 * gallery, truancy-rules and announcement modules use.
 *
 * <p>A category is the gradebook vocabulary row (Homework, Quiz, Test,
 * Project, Participation) plus the school-wide baseline weight an assignment
 * inherits unless it overrides it. There is no stored aggregate here: the row
 * IS the rule, and nothing is summed from it, so nothing can go stale. The
 */
@Controller
@RequestMapping("/superadmin/assignment-categories")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class AssignmentCategoryAdminController {

    private static final int MAX_NAME_LENGTH = 100;
    private static final BigDecimal MAX_DEFAULT_WEIGHT = BigDecimal.valueOf(999.99);

    private final AssignmentCategoryService assignmentCategoryService;

    public AssignmentCategoryAdminController(AssignmentCategoryService assignmentCategoryService) {
        this.assignmentCategoryService = assignmentCategoryService;
    }

    /**
     * Mass-assignment deny-list. The form object is the bound
     * SstsAssignmentCategory entity, so without this a client can post any of
     * these and have it bound even though the form never renders them. All four
     * are server-managed: id is the identity the update handler re-reads from
     * the path, createdAt/updatedAt are @PrePersist/@PreUpdate, and isActive
     * arrives as a separate @RequestParam (see isChecked).
     */
    @InitBinder("category")
    void denyImmutableFields(WebDataBinder binder) {
        binder.setDisallowedFields("id", "createdAt", "updatedAt", "isActive");
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("categories", assignmentCategoryService.findAll());
        return "superadmin/assignment-categories/list";
    }

    @GetMapping("/new")
    public String newCategory(Model model) {
        // A fresh entity already carries the schema defaults (defaultWeight 1.00,
        // isActive true), so the form's empty case is also a valid category and
        // the Active box starts ticked.
        model.addAttribute("category", new SstsAssignmentCategory());
        return "superadmin/assignment-categories/form";
    }

    @PostMapping
    public String create(@ModelAttribute("category") SstsAssignmentCategory category,
                         @RequestParam(name = "isActive", required = false) String isActive,
                         RedirectAttributes redirect) {
        String error = validate(category);
        if (error != null) {
            redirect.addFlashAttribute("error", error);
            return "redirect:/superadmin/assignment-categories/new";
        }
        category.setIsActive(isChecked(isActive));
        try {
            assignmentCategoryService.save(category);
        } catch (DataIntegrityViolationException e) {
            // uq_ssts_assignment_categories_name is the real guarantee (there is
            // no service-side pre-check, and validate() does not check
            // constraints), so a crafted or concurrent POST that slips past the
            // controller-side guards would otherwise be a bare 500.
            redirect.addFlashAttribute("error",
                    "That assignment category was rejected. The name must be unique and not blank, "
                            + "and the default weight must be greater than 0.");
            return "redirect:/superadmin/assignment-categories/new";
        }
        redirect.addFlashAttribute("message", "Assignment category created.");
        return "redirect:/superadmin/assignment-categories";
    }

    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model) {
        return assignmentCategoryService.findById(id)
                .map(category -> {
                    model.addAttribute("category", category);
                    return "superadmin/assignment-categories/form";
                })
                // A missing row is "not found", not a 404: the same convention
                // every other module in this space uses.
                .orElseGet(() -> "redirect:/superadmin/assignment-categories");
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @ModelAttribute("category") SstsAssignmentCategory form,
                         @RequestParam(name = "isActive", required = false) String isActive,
                         RedirectAttributes redirect) {
        String error = validate(form);
        if (error != null) {
            redirect.addFlashAttribute("error", error);
            return "redirect:/superadmin/assignment-categories/" + id + "/edit";
        }
        SstsAssignmentCategory existing = assignmentCategoryService.findById(id).orElse(null);
        if (existing == null) {
            redirect.addFlashAttribute("error", "Assignment category not found.");
            return "redirect:/superadmin/assignment-categories";
        }
        copyMutableFields(form, isChecked(isActive), existing);
        try {
            assignmentCategoryService.save(existing);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "That assignment category was rejected. The name must be unique and not blank, "
                            + "and the default weight must be greater than 0.");
            return "redirect:/superadmin/assignment-categories/" + id + "/edit";
        }
        redirect.addFlashAttribute("message", "Assignment category updated.");
        return "redirect:/superadmin/assignment-categories";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        // AssignmentCategoryService.deleteById returns void, so existence is
        // checked here for the "not found" message. The real guarantee for a
        // category still referenced by an assignment is
        // ssts_assignments.category_id ON DELETE RESTRICT.
        if (assignmentCategoryService.findById(id).isEmpty()) {
            redirect.addFlashAttribute("error", "Assignment category not found.");
            return "redirect:/superadmin/assignment-categories";
        }
        try {
            assignmentCategoryService.deleteById(id);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "That assignment category is still used by one or more assignments. "
                            + "Deactivate it instead, or reassign the assignments first.");
            return "redirect:/superadmin/assignment-categories";
        }
        redirect.addFlashAttribute("message", "Assignment category deleted.");
        return "redirect:/superadmin/assignment-categories";
    }

    /**
     * The same rules the three CHECKs and the UNIQUE constraint enforce, checked
     * here so a bad value is a readable message rather than a 500. Nothing is
     * needed for isActive, which arrives as a raw @RequestParam precisely
     * because an unticked box cannot be expressed by entity binding (see
     * isChecked).
     */
    private String validate(SstsAssignmentCategory category) {
        String name = category.getName();
        if (name == null || name.isBlank()) {
            return "Category name is required.";
        }
        if (name.length() > MAX_NAME_LENGTH) {
            return "Category name must be at most " + MAX_NAME_LENGTH + " characters.";
        }
        BigDecimal weight = category.getDefaultWeight();
        if (weight == null || weight.compareTo(BigDecimal.ZERO) <= 0) {
            return "Default weight must be greater than 0.";
        }
        if (weight.compareTo(MAX_DEFAULT_WEIGHT) > 0) {
            return "Default weight must be at most " + MAX_DEFAULT_WEIGHT + ".";
        }
        return null;
    }

    /**
     * An unticked checkbox is simply ABSENT from the POST, so Spring's data
     * binder never touches the entity's isActive and it keeps its field default
     * of true. On this entity that means an update could never turn a category
     * off -- the untick would be silently ignored -- so isActive is denied to the
     * binder and read from the raw parameter instead. A hidden input sharing the
     * name is NOT an alternative: duplicate parameter names arrive as a
     * String[], which will not convert to boolean.
     */
    private boolean isChecked(String value) {
        return "true".equalsIgnoreCase(value) || "on".equalsIgnoreCase(value) || "1".equals(value);
    }

    /**
     * The single copy of the mutable field list, used by update only. Create
     * binds straight onto a brand-new entity whose id and isActive were denied by
     * the binder, so only isActive needs setting there. Never add a second copy
     * of this list.
     */
    private void copyMutableFields(SstsAssignmentCategory form,
                                   boolean isActive,
                                   SstsAssignmentCategory target) {
        target.setName(form.getName());
        target.setDefaultWeight(form.getDefaultWeight());
        target.setIsActive(isActive);
    }
}