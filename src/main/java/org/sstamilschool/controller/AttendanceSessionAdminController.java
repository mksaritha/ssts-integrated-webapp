package org.sstamilschool.controller;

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

import org.sstamilschool.model.SstsAttendanceSession;
import org.sstamilschool.model.SstsSection;
import org.sstamilschool.service.AttendanceService;
import org.sstamilschool.service.SectionService;

/**
 * Super-admin CRUD for {@code ssts_attendance_sessions}, under the
 * /superadmin/** URL space. Protected by SecurityConfig's
 * .requestMatchers("/superadmin/**").hasRole("SUPER_ADMIN") and @PreAuthorize
 * here as defense in depth -- the same pattern the roles, calendar, team,
 * gallery and announcement modules use.
 *
 * <p>A session is the attendance-taking EVENT (one section, one date, one
 * period). The per-student marks live in {@code ssts_attendance_entries} and are
 * maintained by the attendance-entries module, not here.
 *
 * <p>UNCACHED, like {@link AttendanceService} itself: a session is state a
 * teacher records during a lesson, so a TTL staleness window is not acceptable,
 * and there is nothing for a {@code @CacheEvict} to evict.
 *
 * <p><b>The section arrives as an id, not as a bound object.</b> The form object
 * is the SstsAttendanceSession entity, so binding {@code section.id} directly
 * would build a detached SstsSection carrying nothing but an identifier -- and
 * the reference has to be re-resolved through {@link SectionService} anyway, the
 * same way the donations form posts a plain {@code donorId} rather than
 * smuggling in a whole SstsDonor. {@code section} is therefore on the binder
 * deny-list AND overwritten from the resolved row before the save, so a crafted
 * {@code section.id} cannot smuggle in a different one.
 *
 * <p>The mode vocabulary is stated ONCE, in {@link #ATTENDANCE_MODES}, and the
 * form iterates that list, so the markup cannot offer a value this controller
 * refuses. It is validated here as well as by the database CHECK, because a
 * rejected value would otherwise be a bare 500.
 */
@Controller
@RequestMapping("/superadmin/attendance-sessions")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class AttendanceSessionAdminController {

    /**
     * The three values {@code chk_ssts_attendance_sessions_mode} accepts, in the
     * order the form offers them. Stated here and read by the template's
     * {@code th:each}, so the markup cannot drift from what is validated.
     */
    static final List<String> ATTENDANCE_MODES = List.of("daily", "weekly", "by_period");

    /** The column DEFAULT and the entity's field initializer. */
    static final String DEFAULT_MODE = "daily";

    /**
     * The model attribute the two GET handlers publish the entity under.
     *
     * <p><b>Deliberately not "session".</b> The binder and the POST
     * {@code @ModelAttribute} are named "session" (so the deny-list below
     * applies), but a model attribute literally called "session" is NOT readable
     * from a template: {@code ${session}} resolves to null here, because the name
     * collides with the reserved {@code #session} expression object. Proved by
     * {@code ${session.class.name}}, which throws "Property or field 'name'
     * cannot be found on null".
     *
     * <p>The symptom is silent, which is what makes it worth writing down: the
     * edit form renders as the NEW one -- heading "New attendance session", an
     * action posting to the collection URL instead of {@code /{id}}, no option
     * preselected -- with no error anywhere. {@code AttendanceSessionAdminControllerTest
     * .editFormRendersTheStoredSessionWithItsSectionAndModeSelected} pins all three.
     */
    private static final String FORM_ATTRIBUTE = "attendanceSession";

    /**
     * What a DataIntegrityViolationException means here: the UNIQUE on
     * (section_id, session_date, period) fired, or one of the two CHECKs did.
     * The controller-side guards cannot see either, so without this an admin
     * adding a second session for the same slot would get an opaque 500.
     */
    private static final String REJECTED_MESSAGE =
            "That attendance session was rejected by the database. A section can only have one "
                    + "session per date and period, the period must be at least 1, and the mode "
                    + "must be one of: " + String.join(", ", ATTENDANCE_MODES) + ".";

    private static final String NO_SUCH_SECTION =
            "Section is required, and the one chosen no longer exists.";

    private final AttendanceService attendanceService;
    private final SectionService sectionService;

    public AttendanceSessionAdminController(AttendanceService attendanceService,
            SectionService sectionService) {
        this.attendanceService = attendanceService;
        this.sectionService = sectionService;
    }

    /**
     * Mass-assignment deny-list. The form object is the bound
     * SstsAttendanceSession entity, so without this a client can post any of
     * these and have it bound even though the form never renders them.
     *
     * <p>id/createdAt/updatedAt are server-managed: createdAt/updatedAt are
     * @PrePersist/@PreUpdate, and id is the identity the update handler
     * re-reads from the path. {@code section} is denied because the form posts
     * a plain {@code sectionId} which the handlers resolve through
     * SectionService.
     */
    @InitBinder("session")
    void denyImmutableFields(WebDataBinder binder) {
        binder.setDisallowedFields("id", "createdAt", "updatedAt", "section");
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("attendanceSessions", attendanceService.findAllSessions());
        return "superadmin/attendance-sessions/list";
    }

    @GetMapping("/new")
    public String newSession(Model model) {
        // A fresh entity already carries the schema defaults (mode 'daily',
        // active), so the form's empty case is also a valid session.
        model.addAttribute(FORM_ATTRIBUTE, new SstsAttendanceSession());
        populateFormChoices(model);
        return "superadmin/attendance-sessions/form";
    }

    @PostMapping
    public String create(@ModelAttribute("session") SstsAttendanceSession session,
                         @RequestParam(name = "sectionId", required = false) Long sectionId,
                         RedirectAttributes redirect) {
        String error = validate(session);
        if (error == null) {
            error = resolveSection(sectionId, session);
        }
        if (error == null) {
            try {
                attendanceService.saveSession(session);
            } catch (DataIntegrityViolationException e) {
                error = REJECTED_MESSAGE;
            }
        }
        if (error != null) {
            redirect.addFlashAttribute("error", error);
            return "redirect:/superadmin/attendance-sessions/new";
        }
        redirect.addFlashAttribute("message", "Attendance session created.");
        return "redirect:/superadmin/attendance-sessions";
    }

    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model) {
        SstsAttendanceSession session = attendanceService.findSessionById(id).orElse(null);
        if (session == null) {
            // A missing row is "not found", not a 404: the same convention every
            // other module in this space uses.
            return "redirect:/superadmin/attendance-sessions";
        }
        model.addAttribute(FORM_ATTRIBUTE, session);
        populateFormChoices(model);
        return "superadmin/attendance-sessions/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @ModelAttribute("session") SstsAttendanceSession form,
                         @RequestParam(name = "sectionId", required = false) Long sectionId,
                         RedirectAttributes redirect) {
        // Update loads the existing row and copies the mutable fields onto it
        // rather than saving the bound form object, whose id the binder denied:
        // saving that would either insert a duplicate or, if id were allowed
        // through, retarget someone else's row with a crafted POST.
        SstsAttendanceSession existing = attendanceService.findSessionById(id).orElse(null);
        if (existing == null) {
            // A missing row has nothing to edit, so this is the one failure that
            // returns to the list rather than to the form.
            redirect.addFlashAttribute("error", "Attendance session not found.");
            return "redirect:/superadmin/attendance-sessions";
        }
        String error = validate(form);
        if (error == null) {
            error = resolveSection(sectionId, form);
        }
        if (error == null) {
            copyMutableFields(form, existing);
            try {
                attendanceService.saveSession(existing);
            } catch (DataIntegrityViolationException e) {
                error = REJECTED_MESSAGE;
            }
        }
        if (error != null) {
            redirect.addFlashAttribute("error", error);
            return "redirect:/superadmin/attendance-sessions/" + id + "/edit";
        }
        redirect.addFlashAttribute("message", "Attendance session updated.");
        return "redirect:/superadmin/attendance-sessions";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        // Deleting a session CASCADEs to its entries and their audit rows, which
        // is why each row's delete button carries a per-row confirm prompt.
        boolean deleted = attendanceService.deleteSessionById(id);
        redirect.addFlashAttribute(
                deleted ? "message" : "error",
                deleted ? "Attendance session deleted, along with its entries."
                        : "Attendance session not found.");
        return "redirect:/superadmin/attendance-sessions";
    }

    /**
     * Re-resolves the posted sectionId through SectionService and sets it on the
     * session, so the stored reference is a real row rather than whatever a
     * crafted {@code section.id} claimed. Returns null on success or the
     * message to flash on failure.
     */
    private String resolveSection(Long sectionId, SstsAttendanceSession session) {
        SstsSection section = sectionService.findById(sectionId).orElse(null);
        if (section == null) {
            return NO_SUCH_SECTION;
        }
        session.setSection(section);
        return null;
    }

    /**
     * The rules the CHECKs enforce, checked here so a bad value is a readable
     * message rather than a 500 -- the form's {@code <select>} offering three
     * values is not a whitelist, because a crafted POST can send anything. The
     * period input is optional, so a missing one is valid and only a value below
     * 1 is refused. An unchecked Active box is simply absent from the POST,
     * which binds false, so the flag needs no validation.
     *
     * <p>Also NORMALISES the mode onto the form object: a blank submission
     * falls back to the column default, since the column is NOT NULL.
     */
    private String validate(SstsAttendanceSession session) {
        if (session.getSessionDate() == null) {
            return "Session date must be filled in.";
        }
        if (session.getPeriod() != null && session.getPeriod() < 1) {
            return "Period must be at least 1.";
        }
        String mode = normaliseMode(session.getAttendanceMode());
        if (mode == null) {
            return "Attendance mode must be one of: " + String.join(", ", ATTENDANCE_MODES)
                    + ".";
        }
        session.setAttendanceMode(mode);
        return null;
    }

    /** The default for a blank value, or null for a value outside the vocabulary. */
    private String normaliseMode(String mode) {
        if (mode == null || mode.isBlank()) {
            return DEFAULT_MODE;
        }
        return ATTENDANCE_MODES.contains(mode.trim()) ? mode.trim() : null;
    }

    private void populateFormChoices(Model model) {
        model.addAttribute("sections", sectionService.findAll());
        model.addAttribute("attendanceModes", ATTENDANCE_MODES);
    }

    /**
     * The single copy of the mutable field list, used by update only. Create
     * binds straight onto a brand-new entity whose id was denied by the binder,
     * so there is nothing to copy. The section is not copied straight from the
     * POST -- {@link #resolveSection} has already replaced it on the form with
     * the row it looked up, which is why it can be copied like any other field.
     * Never add a second copy of this list.
     */
    private void copyMutableFields(SstsAttendanceSession form, SstsAttendanceSession target) {
        target.setSection(form.getSection());
        target.setSessionDate(form.getSessionDate());
        target.setPeriod(form.getPeriod());
        target.setAttendanceMode(form.getAttendanceMode());
        target.setIsActive(form.isIsActive());
    }
}