package org.sstamilschool.controller;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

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

import org.sstamilschool.model.SstsAssignment;
import org.sstamilschool.model.SstsAssignmentGrade;
import org.sstamilschool.model.SstsStudent;
import org.sstamilschool.service.AssignmentGradeService;
import org.sstamilschool.service.AssignmentService;
import org.sstamilschool.service.StudentService;

@Controller
@RequestMapping("/superadmin/assignment-grades")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class AssignmentGradeAdminController {

    private static final String LIST_VIEW = "superadmin/assignment-grades/list";
    private static final String FORM_VIEW = "superadmin/assignment-grades/form";
    private static final String LIST_URL = "/superadmin/assignment-grades";
    private static final String NEW_URL = "/superadmin/assignment-grades/new";

    private final AssignmentGradeService assignmentGradeService;
    private final StudentService studentService;
    private final AssignmentService assignmentService;

    public AssignmentGradeAdminController(AssignmentGradeService assignmentGradeService,
                                          StudentService studentService,
                                          AssignmentService assignmentService) {
        this.assignmentGradeService = assignmentGradeService;
        this.studentService = studentService;
        this.assignmentService = assignmentService;
    }

    @InitBinder("grade")
    void denyImmutableFields(WebDataBinder binder) {
        binder.setDisallowedFields("id", "createdAt", "updatedAt", "modifiedBy", "modifiedAt");
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("grades", assignmentGradeService.findAll());
        return LIST_VIEW;
    }

    @GetMapping("/new")
    public String newGrade(Model model) {
        model.addAttribute("grade", new SstsAssignmentGrade());
        addPickers(model);
        return FORM_VIEW;
    }

    @PostMapping
    public String create(@ModelAttribute("grade") SstsAssignmentGrade grade,
                         RedirectAttributes redirect) {
        String problem = validate(grade);
        if (problem != null) {
            redirect.addFlashAttribute("error", problem);
            return "redirect:" + NEW_URL;
        }
        try {
            assignmentGradeService.save(grade);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "That assignment grade could not be saved. Check the student and assignment.");
            return "redirect:" + NEW_URL;
        }
        redirect.addFlashAttribute("message", "Assignment grade created.");
        return "redirect:" + LIST_URL;
    }

    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model) {
        Optional<SstsAssignmentGrade> found = assignmentGradeService.findById(id);
        if (found.isEmpty()) {
            return "redirect:" + LIST_URL;
        }
        model.addAttribute("grade", found.get());
        addPickers(model);
        return FORM_VIEW;
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @ModelAttribute("grade") SstsAssignmentGrade form,
                         RedirectAttributes redirect) {
        Optional<SstsAssignmentGrade> found = assignmentGradeService.findById(id);
        if (found.isEmpty()) {
            redirect.addFlashAttribute("error", "That assignment grade no longer exists.");
            return "redirect:" + LIST_URL;
        }
        String problem = validate(form);
        if (problem != null) {
            redirect.addFlashAttribute("error", problem);
            return "redirect:" + LIST_URL + "/" + id + "/edit";
        }

        SstsAssignmentGrade grade = found.get();
        copyEditableFields(grade, form);
        try {
            assignmentGradeService.save(grade);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "That assignment grade could not be saved. Check the student and assignment.");
            return "redirect:" + LIST_URL + "/" + id + "/edit";
        }
        redirect.addFlashAttribute("message", "Assignment grade updated.");
        return "redirect:" + LIST_URL;
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        if (assignmentGradeService.findById(id).isEmpty()) {
            redirect.addFlashAttribute("error", "That assignment grade no longer exists.");
            return "redirect:" + LIST_URL;
        }
        try {
            assignmentGradeService.deleteById(id);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "That assignment grade could not be deleted because something still references it.");
            return "redirect:" + LIST_URL;
        }
        redirect.addFlashAttribute("message", "Assignment grade deleted.");
        return "redirect:" + LIST_URL;
    }

    private void addPickers(Model model) {
        model.addAttribute("students", studentService.findAll());
        model.addAttribute("assignments", assignmentService.findAll());
    }

    private String validate(SstsAssignmentGrade grade) {
        if (grade.getStudent() == null || grade.getStudent().getId() == null) {
            return "Choose a student.";
        }
        if (grade.getAssignment() == null || grade.getAssignment().getId() == null) {
            return "Choose an assignment.";
        }
        if (grade.getPoints() == null) {
            return "Enter the points earned.";
        }
        return null;
    }

    private void copyEditableFields(SstsAssignmentGrade target, SstsAssignmentGrade source) {
        target.setStudent(source.getStudent());
        target.setAssignment(source.getAssignment());
        target.setPoints(source.getPoints());
        target.setComments(blankToNull(source.getComments()));
        target.setSubmittedAt(source.getSubmittedAt());
        target.setIsLocked(source.isIsLocked());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
