package org.sstamilschool.controller;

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

import org.sstamilschool.model.SstsTestType;
import org.sstamilschool.service.TestTypeService;

/**
 * Super-admin CRUD for the ssts_test_types table, under the /superadmin/** URL
 * space. Protected by SecurityConfig's
 * .requestMatchers("/superadmin/**").hasRole("SUPER_ADMIN") and @PreAuthorize
 * here as defense in depth -- the same pattern the roles, calendar, team,
 * gallery and announcement modules use.
 *
 * <p>A test type is the fixed vocabulary a student's score is recorded against
 * (SAT, ACT, a state assessment), so the name is UNIQUE at the database level
 * and is re-checked here for a readable message. Nothing on a test type is
 * derived from anything else, so there is no aggregate to keep fresh and this
 * module is deliberately UNCACHED: TestTypeService has no @Cacheable, and a
 * stale list here would mean recording a score against the wrong vocabulary.
 *
 * <p>Update loads the existing row and copies the mutable fields onto it rather
 * than trusting the bound entity. The @InitBinder deny-list removes id, so the
 * bound form object has no identity; saving it would either insert a duplicate
 * (id null) or, if id were allowed through, retarget someone else's row with a
 * crafted POST.
 *
 * <p>The two database constraints that can reject a save are translated into
 * flash messages rather than left as a bare 500: uq_ssts_test_types_name (a
 * duplicate name) and, on delete, the RESTRICT foreign key from
 * ssts_test_scores.test_type_id.
 */
@Controller
@RequestMapping("/superadmin/test-types")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class TestTypeAdminController {

    /** Mirrors ssts_test_types.name's varchar(100); maxlength is client-side only. */
    private static final int MAX_NAME_LENGTH = 100;

    private final TestTypeService testTypeService;

    public TestTypeAdminController(TestTypeService testTypeService) {
        this.testTypeService = testTypeService;
    }

    /**
     * Mass-assignment deny-list. The form object is the bound SstsTestType
     * entity, so without this a client can post any of these and have it bound
     * even though the form never renders them. They are all server-managed:
     * createdAt/updatedAt are @PrePersist/@PreUpdate, and id is the identity the
     * update handler re-reads from the path.
     */
    @InitBinder("testType")
    void denyImmutableFields(WebDataBinder binder) {
        binder.setDisallowedFields("id", "createdAt", "updatedAt");
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("testTypes", testTypeService.findAll());
        return "superadmin/test-types/list";
    }

    @GetMapping("/new")
    public String newTestType(Model model) {
        // A fresh entity already carries the schema default (is_active true), so
        // the form's empty case is a valid new test type.
        model.addAttribute("testType", new SstsTestType());
        return "superadmin/test-types/form";
    }

    @PostMapping
    public String create(@ModelAttribute("testType") SstsTestType testType,
                         @RequestParam(name = "isActive", required = false) String isActive,
                         RedirectAttributes redirect) {
        String error = validate(testType);
        if (error != null) {
            redirect.addFlashAttribute("error", error);
            return "redirect:/superadmin/test-types/new";
        }
        testType.setName(testType.getName().trim());
        testType.setIsActive(isChecked(isActive));
        try {
            testTypeService.save(testType);
        } catch (DataIntegrityViolationException e) {
            // uq_ssts_test_types_name is the real guarantee -- there is no
            // service-side uniqueness pre-check to race against -- so a
            // duplicate name is translated into a message, not a 500.
            redirect.addFlashAttribute("error",
                    "That test type name is already in use. Please choose a different one.");
            return "redirect:/superadmin/test-types/new";
        }
        redirect.addFlashAttribute("message", "Test type created.");
        return "redirect:/superadmin/test-types";
    }

    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model) {
        SstsTestType testType = testTypeService.findById(id).orElse(null);
        if (testType == null) {
            // A missing row is "not found", not a 404: the same convention every
            // other module in this space uses.
            return "redirect:/superadmin/test-types";
        }
        model.addAttribute("testType", testType);
        return "superadmin/test-types/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @ModelAttribute("testType") SstsTestType form,
                         @RequestParam(name = "isActive", required = false) String isActive,
                         RedirectAttributes redirect) {
        String error = validate(form);
        if (error != null) {
            redirect.addFlashAttribute("error", error);
            return "redirect:/superadmin/test-types/" + id + "/edit";
        }
        SstsTestType existing = testTypeService.findById(id).orElse(null);
        if (existing == null) {
            redirect.addFlashAttribute("error", "Test type not found.");
            return "redirect:/superadmin/test-types";
        }
        copyMutableFields(form, existing);
        existing.setIsActive(isChecked(isActive));
        try {
            testTypeService.save(existing);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "That test type name is already in use. Please choose a different one.");
            return "redirect:/superadmin/test-types/" + id + "/edit";
        }
        redirect.addFlashAttribute("message", "Test type updated.");
        return "redirect:/superadmin/test-types";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        // TestTypeService.deleteById returns void, so the row is confirmed to
        // exist first; that also keeps a stale bookmark from reading as a
        // successful delete.
        if (testTypeService.findById(id).isEmpty()) {
            redirect.addFlashAttribute("error", "Test type not found.");
            return "redirect:/superadmin/test-types";
        }
        try {
            testTypeService.deleteById(id);
        } catch (DataIntegrityViolationException e) {
            // fk_ssts_test_scores_test_type is ON DELETE RESTRICT, so this is
            // specifically the foreign key from a recorded score. Point at
            // deactivation instead, which keeps the historical scores readable.
            redirect.addFlashAttribute("error",
                    "That test type is still referenced by one or more student scores. "
                            + "Deactivate it instead.");
            return "redirect:/superadmin/test-types";
        }
        redirect.addFlashAttribute("message", "Test type deleted.");
        return "redirect:/superadmin/test-types";
    }

    /**
     * The two things the database would reject -- a blank name
     * (chk_ssts_test_types_name_not_blank) and one longer than the column
     * (character varying(100)) -- checked here so a crafted or pasted value is
     * a readable message rather than a 500.
     */
    private String validate(SstsTestType testType) {
        if (isBlank(testType.getName())) {
            return "Name is required.";
        }
        if (testType.getName().trim().length() > MAX_NAME_LENGTH) {
            return "Name must be " + MAX_NAME_LENGTH + " characters or fewer.";
        }
        return null;
    }

    /**
     * The single copy of the mutable field list, used by update only. Create
     * binds straight onto a brand-new entity whose id was denied by the binder,
     * so there is nothing to copy. Never add a second copy of this list.
     *
     * <p>isActive is deliberately NOT in this list: it is read from the request
     * parameter instead (see isChecked).
     */
    private void copyMutableFields(SstsTestType form, SstsTestType target) {
        target.setName(form.getName().trim());
        target.setDescription(form.getDescription());
    }

    /**
     * An unchecked checkbox is simply ABSENT from the POST, so binding it would
     * silently keep the previous value -- which would make the column impossible
     * to switch off, the one thing it exists for. The answer is therefore read
     * from the parameter as a string, where absence can mean "off".
     *
     * <p>Accepted spellings cover what a browser and a hand-written POST send
     * ("on" is the default checkbox value), and a String avoids the type
     * mismatch that a boolean parameter would turn into a bare 400.
     */
    private boolean isChecked(String value) {
        if (value == null) {
            return false;
        }
        String normalised = value.trim();
        return "on".equalsIgnoreCase(normalised)
                || "true".equalsIgnoreCase(normalised)
                || "yes".equalsIgnoreCase(normalised)
                || "1".equals(normalised);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}