package org.sstamilschool.controller;

import java.math.BigDecimal;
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

import org.sstamilschool.model.SstsGradingScale;
import org.sstamilschool.service.GradingScaleService;

/**
 * Super-admin CRUD for the ssts_grading_scales table, under the
 * /superadmin/** URL space. Protected by SecurityConfig's
 * .requestMatchers("/superadmin/**").hasRole("SUPER_ADMIN") and @PreAuthorize
 * here as defense in depth -- the same shape the other eight modules use.
 *
 * <p>Two classes of field are deliberately bound differently:
 * <ul>
 *   <li>{@code id}, {@code createdAt} and {@code updatedAt} are server-managed
 *       and are refused by the {@code @InitBinder}.</li>
 *   <li>The three booleans are read as separate {@code @RequestParam}s with
 *       {@code defaultValue} so that an unchecked checkbox (simply absent from
 *       the POST) lands as the intended "off" answer instead of keeping the
 *       entity's stored value.</li>
 * </ul>
 */
@Controller
@RequestMapping("/superadmin/grading-scales")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class GradingScaleAdminController {

    private static final int MAX_NAME_LENGTH = 100;

    private final GradingScaleService gradingScaleService;

    public GradingScaleAdminController(GradingScaleService gradingScaleService) {
        this.gradingScaleService = gradingScaleService;
    }

    @InitBinder("scale")
    void denyImmutableFields(WebDataBinder binder) {
        binder.setDisallowedFields("id", "createdAt", "updatedAt");
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("scales", gradingScaleService.findAll());
        return "superadmin/grading-scales/list";
    }

    @GetMapping("/new")
    public String newScale(Model model) {
        model.addAttribute("scale", new SstsGradingScale());
        return "superadmin/grading-scales/form";
    }

    @PostMapping
    public String create(@ModelAttribute("scale") SstsGradingScale scale,
                         @RequestParam(name = "isWeighted", defaultValue = "false") boolean isWeighted,
                         @RequestParam(name = "isDefault", defaultValue = "false") boolean isDefault,
                         @RequestParam(name = "isActive", defaultValue = "false") boolean isActive,
                         RedirectAttributes redirect) {
        String problem = validate(scale);
        if (problem != null) {
            redirect.addFlashAttribute("error", problem);
            return "redirect:/superadmin/grading-scales/new";
        }
        scale.setIsWeighted(isWeighted);
        scale.setIsDefault(isDefault);
        scale.setIsActive(isActive);
        try {
            gradingScaleService.save(scale);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "That grading scale could not be saved. Check that the boundaries are numeric and "
                            + "strictly descending (A > B > C > D).");
            return "redirect:/superadmin/grading-scales/new";
        }
        redirect.addFlashAttribute("message", "Grading scale created.");
        return "redirect:/superadmin/grading-scales";
    }

    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model) {
        Optional<SstsGradingScale> existing = gradingScaleService.findById(id);
        if (existing.isEmpty()) {
            return "redirect:/superadmin/grading-scales";
        }
        model.addAttribute("scale", existing.get());
        return "superadmin/grading-scales/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @ModelAttribute("scale") SstsGradingScale form,
                         @RequestParam(name = "isWeighted", defaultValue = "false") boolean isWeighted,
                         @RequestParam(name = "isDefault", defaultValue = "false") boolean isDefault,
                         @RequestParam(name = "isActive", defaultValue = "false") boolean isActive,
                         RedirectAttributes redirect) {
        Optional<SstsGradingScale> existing = gradingScaleService.findById(id);
        if (existing.isEmpty()) {
            return "redirect:/superadmin/grading-scales";
        }
        String problem = validate(form);
        if (problem != null) {
            redirect.addFlashAttribute("error", problem);
            return "redirect:/superadmin/grading-scales/" + id + "/edit";
        }
        SstsGradingScale scale = existing.get();
        scale.setName(form.getName().trim());
        scale.setMinA(form.getMinA());
        scale.setMinB(form.getMinB());
        scale.setMinC(form.getMinC());
        scale.setMinD(form.getMinD());
        scale.setIsWeighted(isWeighted);
        scale.setIsDefault(isDefault);
        scale.setIsActive(isActive);
        try {
            gradingScaleService.save(scale);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "That grading scale could not be saved. Check that the boundaries are numeric and "
                            + "strictly descending (A > B > C > D).");
            return "redirect:/superadmin/grading-scales/" + id + "/edit";
        }
        redirect.addFlashAttribute("message", "Grading scale updated.");
        return "redirect:/superadmin/grading-scales";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        if (gradingScaleService.findById(id).isEmpty()) {
            redirect.addFlashAttribute("error", "Grading scale not found.");
            return "redirect:/superadmin/grading-scales";
        }
        try {
            gradingScaleService.deleteById(id);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "That grading scale is still referenced and cannot be deleted.");
            return "redirect:/superadmin/grading-scales";
        }
        redirect.addFlashAttribute("message", "Grading scale deleted.");
        return "redirect:/superadmin/grading-scales";
    }

    private String validate(SstsGradingScale scale) {
        if (scale.getName() == null || scale.getName().isBlank()) {
            return "Name is required.";
        }
        if (scale.getName().trim().length() > MAX_NAME_LENGTH) {
            return "Name must be " + MAX_NAME_LENGTH + " characters or fewer.";
        }
        if (scale.getMinA() == null) {
            return "Minimum A is required.";
        }
        if (scale.getMinB() == null) {
            return "Minimum B is required.";
        }
        if (scale.getMinC() == null) {
            return "Minimum C is required.";
        }
        if (scale.getMinD() == null) {
            return "Minimum D is required.";
        }
        return null;
    }
}
