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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import org.sstamilschool.model.SstsAssignment;
import org.sstamilschool.service.AssignmentService;
import org.sstamilschool.service.SectionService;
import org.sstamilschool.service.AssignmentCategoryService;

/**
 * Super-admin CRUD for the ssts_assignments table, under the /superadmin/**
 * URL space. Protected by SecurityConfig's
 * .requestMatchers("/superadmin/**").hasRole("SUPER_ADMIN") and @PreAuthorize
 * here as defense in depth -- the same pattern the calendar, team, gallery and
 * announcement modules use.
 */
@Controller
@RequestMapping("/superadmin/assignments")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class AssignmentAdminController {

    private final AssignmentService assignmentService;
    private final SectionService sectionService;
    private final AssignmentCategoryService assignmentCategoryService;

    public AssignmentAdminController(AssignmentService assignmentService,
                                     SectionService sectionService,
                                     AssignmentCategoryService assignmentCategoryService) {
        this.assignmentService = assignmentService;
        this.sectionService = sectionService;
        this.assignmentCategoryService = assignmentCategoryService;
    }

    /**
     * Mass-assignment deny-list. The form object is the bound SstsAssignment entity,
     * so without this a client can post any of these and have it bound even
     * though the form never renders them.
     */
    @InitBinder("assignment")
    void denyImmutableFields(WebDataBinder binder) {
        binder.setDisallowedFields("id", "createdAt", "updatedAt");
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("assignments", assignmentService.findAll());
        return "superadmin/assignments/list";
    }

    @GetMapping("/new")
    public String newAssignment(Model model) {
        SstsAssignment assignment = new SstsAssignment();
        model.addAttribute("assignment", assignment);
        model.addAttribute("sections", sectionService.findAll());
        model.addAttribute("categories", assignmentCategoryService.findAll());
        return "superadmin/assignments/form";
    }

    @PostMapping
    public String create(@ModelAttribute("assignment") SstsAssignment assignment,
                         RedirectAttributes redirect) {
        if (assignment.getSection() == null || assignment.getSection().getId() == null) {
            redirect.addFlashAttribute("error", "Section is required.");
            return "redirect:/superadmin/assignments/new";
        }
        if (assignment.getCategory() == null || assignment.getCategory().getId() == null) {
            redirect.addFlashAttribute("error", "Category is required.");
            return "redirect:/superadmin/assignments/new";
        }
        if (assignment.getMaxPoints() == null || assignment.getMaxPoints().compareTo(BigDecimal.ZERO) <= 0) {
            redirect.addFlashAttribute("error", "Max points must be greater than zero.");
            return "redirect:/superadmin/assignments/new";
        }
        if (assignment.getWeight() != null && assignment.getWeight().compareTo(BigDecimal.ZERO) < 0) {
            redirect.addFlashAttribute("error", "Weight cannot be negative.");
            return "redirect:/superadmin/assignments/new";
        }
        try {
            assignmentService.save(assignment);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "Failed to create assignment. Please check your input and try again.");
            return "redirect:/superadmin/assignments/new";
        }
        redirect.addFlashAttribute("message", "Assignment created.");
        return "redirect:/superadmin/assignments";
    }

    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model) {
        SstsAssignment assignment = assignmentService.findById(id).orElse(null);
        if (assignment == null) {
            return "redirect:/superadmin/assignments";
        }
        model.addAttribute("assignment", assignment);
        model.addAttribute("sections", sectionService.findAll());
        model.addAttribute("categories", assignmentCategoryService.findAll());
        return "superadmin/assignments/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @ModelAttribute("assignment") SstsAssignment form,
                         RedirectAttributes redirect) {
        SstsAssignment existing = assignmentService.findById(id).orElse(null);
        if (existing == null) {
            return "redirect:/superadmin/assignments";
        }
        if (form.getSection() == null || form.getSection().getId() == null) {
            redirect.addFlashAttribute("error", "Section is required.");
            return "redirect:/superadmin/assignments/" + id + "/edit";
        }
        if (form.getCategory() == null || form.getCategory().getId() == null) {
            redirect.addFlashAttribute("error", "Category is required.");
            return "redirect:/superadmin/assignments/" + id + "/edit";
        }
        if (form.getMaxPoints() == null || form.getMaxPoints().compareTo(BigDecimal.ZERO) <= 0) {
            redirect.addFlashAttribute("error", "Max points must be greater than zero.");
            return "redirect:/superadmin/assignments/" + id + "/edit";
        }
        if (form.getWeight() != null && form.getWeight().compareTo(BigDecimal.ZERO) < 0) {
            redirect.addFlashAttribute("error", "Weight cannot be negative.");
            return "redirect:/superadmin/assignments/" + id + "/edit";
        }
        try {
            existing.setSection(form.getSection());
            existing.setTitle(form.getTitle());
            existing.setDescription(form.getDescription());
            existing.setDueDate(form.getDueDate());
            existing.setMaxPoints(form.getMaxPoints());
            existing.setCategory(form.getCategory());
            existing.setWeight(form.getWeight());
            existing.setIsPublished(form.isIsPublished());
            assignmentService.save(existing);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "Failed to update assignment. Please check your input and try again.");
            return "redirect:/superadmin/assignments/" + id + "/edit";
        }
        redirect.addFlashAttribute("message", "Assignment updated.");
        return "redirect:/superadmin/assignments";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            if (assignmentService.findById(id).isPresent()) {
                assignmentService.deleteById(id);
                redirect.addFlashAttribute("message", "Assignment deleted.");
            } else {
                redirect.addFlashAttribute("error", "Assignment not found.");
            }
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "That assignment is still referenced. Remove references first.");
        }
        return "redirect:/superadmin/assignments";
    }
}