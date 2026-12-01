package org.sstamilschool.controller;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.EmptyResultDataAccessException;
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

import org.sstamilschool.model.SstsClassroom;
import org.sstamilschool.model.SstsLocation;
import org.sstamilschool.service.ClassroomService;
import org.sstamilschool.service.LocationService;
import org.sstamilschool.util.SchoolTime;

/**
 * Super-admin CRUD for the ssts_classrooms table, under the /superadmin/** URL
 * space. Protected by SecurityConfig's
 * .requestMatchers("/superadmin/**").hasRole("SUPER_ADMIN") and @PreAuthorize
 * here as defense in depth -- the same pattern the calendar, team, gallery,
 * announcement and role modules use.
 *
 * <p>A classroom is a physical room inside a location, unique by
 * (location_id, name): two sites may each have a "Room 1". The location
 * therefore travels as a PLAIN {@code locationId} request parameter and is
 * re-resolved through {@link LocationService}, never as a bound
 * {@code SstsLocation}. Binding {@code location.id} would leave a transient
 * entity carrying only an identifier on the classroom, and persisting that
 * fails at flush; this is the same trust boundary the users module applies to
 * {@code roleId} and the donations module to {@code donorId}.
 *
 * <p>There is no ClassroomAdminService.update(): this controller loads the
 * stored row and copies the editable fields onto it before saving, so id and
 * createdAt survive an edit. Saving the bound form object instead would INSERT
 * a second classroom, because the form object has no identifier.
 *
 * <p>The checks in {@link #validate} mirror CHECK constraints in schema.sql
 * (chk_ssts_classrooms_size, chk_ssts_classrooms_dates,
 * chk_ssts_classrooms_active_consistent) and uq_ssts_classrooms_location_name.
 * The proactive checks give a readable message where the form already held the
 * information; the DataIntegrityViolationException catch is the backstop for the
 * unique constraint, which a concurrent insert can trip after any
 * check-then-act validation has already passed.
 */
@Controller
@RequestMapping("/superadmin/classrooms")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class ClassroomAdminController {

    /** schema.sql declares ssts_classrooms.name as character varying(60). */
    static final int NAME_MAX_LENGTH = 60;

    private static final String DUPLICATE_NAME_MESSAGE =
            "That classroom name is already used at this location. Names are unique within a location.";

    private static final String IN_USE_MESSAGE =
            "That classroom is assigned to a grade and cannot be deleted. "
                    + "Move the grade first, or deactivate the classroom instead.";

    private final ClassroomService classroomService;
    private final LocationService locationService;

    public ClassroomAdminController(ClassroomService classroomService,
                                    LocationService locationService) {
        this.classroomService = classroomService;
        this.locationService = locationService;
    }

    /**
     * Mass-assignment deny-list. The form object is the bound SstsClassroom
     * entity, so without this a client can post an id and have the save target
     * retargeted onto another row even though the form never renders one. The
     * update handler additionally copies fields one by one, so both layers are
     * intentional.
     */
    @InitBinder("classroom")
    void denyImmutableFields(WebDataBinder binder) {
        binder.setDisallowedFields("id", "createdAt", "updatedAt");
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("classrooms", classroomService.findAll());
        return "superadmin/classrooms/list";
    }

    @GetMapping("/new")
    public String newClassroom(Model model) {
        model.addAttribute("classroom", new SstsClassroom());
        model.addAttribute("locations", locationService.findAll());
        return "superadmin/classrooms/form";
    }

    @PostMapping
    public String create(@ModelAttribute("classroom") SstsClassroom classroom,
                         @RequestParam(name = "locationId", required = false) Long locationId,
                         @RequestParam(name = "isActive", required = false, defaultValue = "false") boolean isActive,
                         RedirectAttributes redirect) {
        applySubmission(classroom, isActive);
        classroom.setName(trimmedName(classroom.getName()));

        SstsLocation location = resolveLocation(locationId);
        String problem = validate(classroom, locationId, location);
        if (problem != null) {
            redirect.addFlashAttribute("error", problem);
            return "redirect:/superadmin/classrooms/new";
        }
        classroom.setLocation(location);

        try {
            classroomService.save(classroom);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error", DUPLICATE_NAME_MESSAGE);
            return "redirect:/superadmin/classrooms/new";
        }
        redirect.addFlashAttribute("message", "Classroom created.");
        return "redirect:/superadmin/classrooms";
    }

    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model) {
        Optional<SstsClassroom> classroom = classroomService.findById(id);
        if (classroom.isEmpty()) {
            // A missing row is "not found", not a 404: the module redirects to
            // its list, matching every other super-admin screen.
            return "redirect:/superadmin/classrooms";
        }
        model.addAttribute("classroom", classroom.get());
        model.addAttribute("locations", locationService.findAll());
        return "superadmin/classrooms/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @ModelAttribute("classroom") SstsClassroom form,
                         @RequestParam(name = "locationId", required = false) Long locationId,
                         @RequestParam(name = "isActive", required = false, defaultValue = "false") boolean isActive,
                         RedirectAttributes redirect) {
        Optional<SstsClassroom> found = classroomService.findById(id);
        if (found.isEmpty()) {
            return "redirect:/superadmin/classrooms";
        }
        // Copy onto the STORED row: the form object carries no id, so saving it
        // would insert a second classroom and lose createdAt.
        SstsClassroom classroom = found.get();
        classroom.setName(form.getName());
        classroom.setSize(form.getSize());
        classroom.setStartDate(form.getStartDate());
        classroom.setEndDate(form.getEndDate());
        applySubmission(classroom, isActive);
        classroom.setName(trimmedName(classroom.getName()));

        SstsLocation location = resolveLocation(locationId);
        String problem = validate(classroom, locationId, location);
        if (problem != null) {
            redirect.addFlashAttribute("error", problem);
            return "redirect:/superadmin/classrooms/" + id + "/edit";
        }
        classroom.setLocation(location);

        try {
            classroomService.save(classroom);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error", DUPLICATE_NAME_MESSAGE);
            return "redirect:/superadmin/classrooms/" + id + "/edit";
        }
        redirect.addFlashAttribute("message", "Classroom updated.");
        return "redirect:/superadmin/classrooms";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        if (classroomService.findById(id).isEmpty()) {
            redirect.addFlashAttribute("error", "Classroom not found.");
            return "redirect:/superadmin/classrooms";
        }
        try {
            classroomService.deleteById(id);
        } catch (EmptyResultDataAccessException e) {
            // The pre-check above is the readable path; this is the race where the
            // row disappears between the two calls.
            redirect.addFlashAttribute("error", "Classroom not found.");
            return "redirect:/superadmin/classrooms";
        } catch (DataIntegrityViolationException e) {
            // fk_ssts_grades_classroom is ON DELETE RESTRICT, so a room a grade
            // is assigned to cannot vanish. The database is the guarantee; this
            // is the readable message.
            redirect.addFlashAttribute("error", IN_USE_MESSAGE);
            return "redirect:/superadmin/classrooms";
        }
        redirect.addFlashAttribute("message", "Classroom deleted.");
        return "redirect:/superadmin/classrooms";
    }

    /**
     * Fills in the two values the POST cannot carry.
     *
     * <p>isActive: an unchecked checkbox is simply ABSENT from the POST, so the
     * handler declares it {@code defaultValue = "false"} -- left to the binder
     * it would leave the entity field at its Java default, which is true, and
     * "deactivate" would silently do nothing.
     *
     * <p>startDate: ssts_classrooms.start_date is NOT NULL and the schema
     * defaults it to CURRENT_DATE, so a blank form value becomes the school day
     * rather than a failed INSERT. SchoolTime, not LocalDate.now(): the app runs
     * UTC while the school is US Eastern.
     */
    private void applySubmission(SstsClassroom classroom, boolean isActive) {
        if (classroom.getStartDate() == null) {
            classroom.setStartDate(SchoolTime.today());
        }
        classroom.setIsActive(isActive);
    }

    private SstsLocation resolveLocation(Long locationId) {
        return locationId == null ? null : locationService.findById(locationId).orElse(null);
    }

    /**
     * Trims so " Room 1 " cannot sit beside "Room 1" as a second row in the same
     * location -- (location_id, name) is the identity this table is unique on.
     */
    private static String trimmedName(String name) {
        return name == null ? null : name.trim();
    }

    /** Returns a user-facing problem, or null when the submission is acceptable. */
    private String validate(SstsClassroom classroom, Long locationId, SstsLocation location) {
        String name = classroom.getName();
        if (name == null || name.isBlank()) {
            return "Classroom name is required.";
        }
        if (name.length() > NAME_MAX_LENGTH) {
            // maxlength is client-side only, and this form is also reachable by
            // a crafted POST.
            return "Classroom name must be " + NAME_MAX_LENGTH + " characters or fewer.";
        }
        if (classroom.getSize() == null || classroom.getSize() < 1) {
            return "Capacity must be at least 1.";
        }
        if (classroom.getStartDate() == null) {
            return "Start date is required.";
        }
        LocalDate endDate = classroom.getEndDate();
        if (endDate != null && endDate.isBefore(classroom.getStartDate())) {
            return "The end date cannot be before the start date.";
        }
        // Missing-input errors are reported before the cross-field rule below.
        // Order matters here: an unticked Active box arrives as isActive=false,
        // so checking the deactivation rule first would blame a missing end date
        // for a submission that is merely missing its location.
        if (locationId == null) {
            return "Please choose a location.";
        }
        if (location == null) {
            return "That location no longer exists. Please choose another.";
        }
        if (!classroom.isIsActive() && endDate == null) {
            // chk_ssts_classrooms_active_consistent: a room is retired by giving
            // it an end date, so deactivating one needs that date too.
            return "A deactivated classroom needs an end date. Add one, or leave the classroom active.";
        }
        return null;
    }
}