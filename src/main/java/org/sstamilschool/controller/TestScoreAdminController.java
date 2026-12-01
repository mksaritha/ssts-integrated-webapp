package org.sstamilschool.controller;

import java.math.BigDecimal;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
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

import org.sstamilschool.model.SstsTestScore;
import org.sstamilschool.model.SstsUser;
import org.sstamilschool.service.StudentService;
import org.sstamilschool.service.TestScoreService;
import org.sstamilschool.service.TestTypeService;

/**
 * Super-admin CRUD for {@code ssts_test_scores}, under the /superadmin/** URL
 * space. Protected by SecurityConfig's
 * .requestMatchers("/superadmin/**").hasRole("SUPER_ADMIN") and @PreAuthorize
 * here as defense in depth -- the same pattern the roles, calendar, team,
 * gallery, announcement, donor and donation modules use.
 *
 * <p>The form object is the bound SstsTestScore entity and the two foreign keys
 * post as nested paths ({@code student.id}, {@code testType.id}), which Spring's
 * WebDataBinder auto-grows into a stub reference. Only the two dropdowns offer
 * ids; a crafted POST can name a different existing id, but it can never attach
 * a whole SstsStudent or SstsTestType object, and the NOT NULL join columns
 * still decide what is actually stored.
 *
 * <p><strong>recordedBy is server-owned.</strong> ssts_test_scores.recorded_by is
 * NOT NULL, and the column answers "who entered this score", so it is denied to
 * the binder, stamped from the signed-in principal on create, and PRESERVED on
 * update -- an edit by a different admin must not rewrite who originally
 * recorded the row. The recorder is taken from the principal (that is
 * authentication) rather than re-read from the database, because a stale
 * principal snapshot is a better answer than none for an audit column and no
 * request can retarget an id it does not control.
 *
 * <p>The mapping from form to row lives here rather than in the service because
 * TestScoreService is plain CRUD ({@code findAll/findById/save/deleteById}) and
 * owns no rules of its own. That is also why there is no @CacheEvict: the module
 * is deliberately uncached, so a stale score can never be shown.
 */
@Controller
@RequestMapping("/superadmin/test-scores")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class TestScoreAdminController {

    private static final String LIST_VIEW = "superadmin/test-scores/list";
    private static final String FORM_VIEW = "superadmin/test-scores/form";
    private static final String LIST_URL = "/superadmin/test-scores";
    private static final String NEW_URL = "/superadmin/test-scores/new";

    /** Mirrors the entity's own default, so a blank field cannot store null. */
    static final BigDecimal DEFAULT_MAX_SCORE = new BigDecimal("100.00");

    private final TestScoreService testScoreService;
    private final StudentService studentService;
    private final TestTypeService testTypeService;

    public TestScoreAdminController(TestScoreService testScoreService,
                                    StudentService studentService,
                                    TestTypeService testTypeService) {
        this.testScoreService = testScoreService;
        this.studentService = studentService;
        this.testTypeService = testTypeService;
    }

    /**
     * Mass-assignment deny-list. The form never renders these, so without this a
     * client can post them and have them bound anyway: id/createdAt/updatedAt
     * are server-managed (created_at is updatable = false at the column), and
     * recordedBy is the audit column described above.
     */
    @InitBinder("score")
    void denyServerOwnedFields(WebDataBinder binder) {
        binder.setDisallowedFields("id", "createdAt", "updatedAt", "recordedBy");
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("scores", testScoreService.findAll());
        return LIST_VIEW;
    }

    @GetMapping("/new")
    public String newScore(Model model) {
        model.addAttribute("score", new SstsTestScore());
        addPickers(model);
        return FORM_VIEW;
    }

    @PostMapping
    public String create(@ModelAttribute("score") SstsTestScore score,
                         Authentication authentication,
                         RedirectAttributes redirect) {
        SstsUser recorder = recorder(authentication);
        if (recorder == null) {
            // Not a case the app can reach (the principal is always an SstsUser),
            // but a silent null here would be a NOT NULL violation at flush.
            redirect.addFlashAttribute("error",
                    "Could not tell which user is recording this score. Please sign in again and retry.");
            return "redirect:" + NEW_URL;
        }
        score.setRecordedBy(recorder);

        String problem = validate(score);
        if (problem != null) {
            redirect.addFlashAttribute("error", problem);
            return "redirect:" + NEW_URL;
        }
        try {
            testScoreService.save(score);
        } catch (DataIntegrityViolationException e) {
            // The join columns and the decimal widths are enforced by the
            // database, so translate them into the same readable message instead
            // of letting them become a bare 500.
            redirect.addFlashAttribute("error",
                    "That test score could not be saved. Check the student, test type and the two scores.");
            return "redirect:" + NEW_URL;
        }
        redirect.addFlashAttribute("message", "Test score created.");
        return "redirect:" + LIST_URL;
    }

    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model) {
        Optional<SstsTestScore> found = testScoreService.findById(id);
        if (found.isEmpty()) {
            // A missing row is "not found", not a 404 -- the same answer the other
            // modules give, so a stale bookmark lands on the list.
            return "redirect:" + LIST_URL;
        }
        model.addAttribute("score", found.get());
        addPickers(model);
        return FORM_VIEW;
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @ModelAttribute("score") SstsTestScore form,
                         RedirectAttributes redirect) {
        Optional<SstsTestScore> found = testScoreService.findById(id);
        if (found.isEmpty()) {
            redirect.addFlashAttribute("error", "That test score no longer exists.");
            return "redirect:" + LIST_URL;
        }
        String problem = validate(form);
        if (problem != null) {
            redirect.addFlashAttribute("error", problem);
            return "redirect:" + LIST_URL + "/" + id + "/edit";
        }

        // Copy onto the STORED row rather than saving the bound one, so id,
        // createdAt and recordedBy survive: the bound object is a login-time
        // shape, and a different admin editing today must not appear as the
        // person who recorded the score.
        SstsTestScore existing = found.get();
        existing.setStudent(form.getStudent());
        existing.setTestType(form.getTestType());
        existing.setTestDate(form.getTestDate());
        existing.setScore(form.getScore());
        existing.setMaxScore(form.getMaxScore());
        existing.setUploadedFile(blankToNull(form.getUploadedFile()));
        existing.setNotes(blankToNull(form.getNotes()));

        try {
            testScoreService.save(existing);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "That test score could not be saved. Check the student, test type and the two scores.");
            return "redirect:" + LIST_URL + "/" + id + "/edit";
        }
        redirect.addFlashAttribute("message", "Test score updated.");
        return "redirect:" + LIST_URL;
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        // The existence check is for the message, not the guarantee: the delete
        // itself is the authority.
        if (testScoreService.findById(id).isEmpty()) {
            redirect.addFlashAttribute("error", "That test score no longer exists.");
            return "redirect:" + LIST_URL;
        }
        try {
            testScoreService.deleteById(id);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "That test score could not be deleted because something still references it.");
            return "redirect:" + LIST_URL;
        }
        redirect.addFlashAttribute("message", "Test score deleted.");
        return "redirect:" + LIST_URL;
    }

    /** Both dropdown sources. Uncached reads of a handful of rows, once per form view. */
    private void addPickers(Model model) {
        model.addAttribute("students", studentService.findAll());
        model.addAttribute("testTypes", testTypeService.findAll());
    }

    /** Returns a readable problem, or null when the form is acceptable. */
    private String validate(SstsTestScore score) {
        if (score.getStudent() == null || score.getStudent().getId() == null) {
            return "Choose a student.";
        }
        if (score.getTestType() == null || score.getTestType().getId() == null) {
            return "Choose a test type.";
        }
        if (score.getTestDate() == null) {
            return "A test date is required.";
        }
        if (score.getScore() == null) {
            return "A score is required.";
        }
        if (score.getScore().signum() < 0) {
            return "A score cannot be negative.";
        }
        if (score.getMaxScore() == null) {
            score.setMaxScore(DEFAULT_MAX_SCORE);
        }
        if (score.getMaxScore().signum() <= 0) {
            return "The maximum score must be greater than zero.";
        }
        if (score.getScore().compareTo(score.getMaxScore()) > 0) {
            return "The score cannot be greater than the maximum score.";
        }
        if (score.getUploadedFile() != null && score.getUploadedFile().length() > 500) {
            return "The uploaded file reference is too long (500 characters maximum).";
        }
        score.setUploadedFile(blankToNull(score.getUploadedFile()));
        score.setNotes(blankToNull(score.getNotes()));
        return null;
    }

    /**
     * The acting principal is the SstsUser entity, resolved exactly as in
     * TeamAdminController.currentUserId() and UserAdminController: read the
     * Authentication off the SecurityContext and take its PRINCIPAL. Handing the
     * handler a {@code java.security.Principal} would NOT work, because Spring
     * Security's request wrapper makes {@code request.getUserPrincipal()} return
     * the Authentication token itself rather than the entity behind it.
     *
     * <p>Null for any other principal shape (a slice test using a plain Spring
     * Security user, say), and a null is refused rather than saved, because the
     * column is NOT NULL.
     */
    private SstsUser recorder(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof SstsUser user)) {
            return null;
        }
        return user;
    }

    /** An empty box means "nothing recorded", not a stored empty string. */
    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}