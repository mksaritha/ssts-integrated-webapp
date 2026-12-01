package org.sstamilschool.controller;

import java.util.regex.Pattern;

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

import org.sstamilschool.model.SstsLocation;
import org.sstamilschool.service.LocationService;
import org.sstamilschool.util.SchoolTime;

/**
 * Super-admin CRUD for the ssts_locations table (physical school sites), under
 * the /superadmin/** URL space. Protected by SecurityConfig's
 * .requestMatchers("/superadmin/**").hasRole("SUPER_ADMIN") and @PreAuthorize
 * here as defense in depth -- the same pattern the roles, calendar, team,
 * gallery and announcement modules use.
 *
 * <p>Follows the app's established CRUD shape: the ENTITY is the form object
 * ({@code @ModelAttribute("location")}), this controller validates and redirects
 * with a flash message, and LocationService does the save.
 *
 * <p>An update copies the bound form onto the row that was just LOADED rather
 * than saving the bound object directly. That is what keeps {@code id} and
 * {@code createdAt} server-owned even though the binder deny-list already
 * refuses them, and it means an unknown id is answered with a redirect instead
 * of an INSERT.
 *
 * <p>There is no centralized exception handler in this project, so the two
 * failure paths are caught per method. Both are cases where the DATABASE is the
 * only real authority, which is why the same condition is also checked in Java
 * below: without a readable message a CHECK violation becomes a bare 500.
 */
@Controller
@RequestMapping("/superadmin/locations")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class LocationAdminController {

    /**
     * Transcription of chk_ssts_locations_phone1 / _phone2 from sql/schema.sql.
     * A pasted value with a letter in it ("x1234", "main line") is refused here
     * with a readable message instead of surfacing the CHECK as a 500.
     */
    private static final Pattern PHONE = Pattern.compile("^[0-9+(). -]{7,25}$");

    static final String REQUIRED_MESSAGE =
            "Name, street, city, state, ZIP, phone and facility contact are required.";

    private final LocationService locationService;

    public LocationAdminController(LocationService locationService) {
        this.locationService = locationService;
    }

    /**
     * Mass-assignment deny-list: the form object is the bound SstsLocation
     * entity, so without this a crafted POST can set any of these even though the
     * form never renders them. The id is taken from the path variable instead,
     * so a POST to /superadmin/locations/1 cannot write onto another row.
     */
    @InitBinder("location")
    void denyImmutableFields(WebDataBinder binder) {
        binder.setDisallowedFields("id", "createdAt", "updatedAt");
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("locations", locationService.findAll());
        return "superadmin/locations/list";
    }

    @GetMapping("/new")
    public String newLocation(Model model) {
        SstsLocation location = new SstsLocation();
        // start_date is NOT NULL with no entity-side default, so an unset value
        // would fail the INSERT. Not LocalDate.now(): the server runs UTC and
        // would pre-date a site opened this evening by a day.
        location.setStartDate(SchoolTime.today());
        model.addAttribute("location", location);
        return "superadmin/locations/form";
    }

    @PostMapping
    public String create(@ModelAttribute("location") SstsLocation location,
                         RedirectAttributes redirect) {
        String invalid = validationError(location);
        if (invalid != null) {
            redirect.addFlashAttribute("error", invalid);
            return "redirect:/superadmin/locations/new";
        }
        try {
            locationService.save(location);
        } catch (DataIntegrityViolationException e) {
            // uq_ssts_locations_name is a check-then-act race the database still
            // decides, plus the date/phone CHECKs. Translate to a flash.
            redirect.addFlashAttribute("error",
                    "That location could not be saved: the name is already taken, "
                            + "or a date or phone value breaks the field rules.");
            return "redirect:/superadmin/locations/new";
        }
        redirect.addFlashAttribute("message", "Location created.");
        return "redirect:/superadmin/locations";
    }

    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model, RedirectAttributes redirect) {
        SstsLocation location = locationService.findById(id).orElse(null);
        if (location == null) {
            // Matches the app's convention: a missing row is "not found", not a 404.
            redirect.addFlashAttribute("error", "That location no longer exists.");
            return "redirect:/superadmin/locations";
        }
        model.addAttribute("location", location);
        return "superadmin/locations/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @ModelAttribute("location") SstsLocation form,
                         RedirectAttributes redirect) {
        SstsLocation existing = locationService.findById(id).orElse(null);
        if (existing == null) {
            redirect.addFlashAttribute("error", "That location no longer exists.");
            return "redirect:/superadmin/locations";
        }
        String invalid = validationError(form);
        if (invalid != null) {
            redirect.addFlashAttribute("error", invalid);
            return "redirect:/superadmin/locations/" + id + "/edit";
        }
        copyFields(existing, form);
        try {
            locationService.save(existing);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "That location could not be saved: the name is already taken, "
                            + "or a date or phone value breaks the field rules.");
            return "redirect:/superadmin/locations/" + id + "/edit";
        }
        redirect.addFlashAttribute("message", "Location updated.");
        return "redirect:/superadmin/locations";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        if (locationService.findById(id).isEmpty()) {
            redirect.addFlashAttribute("error", "Location not found.");
            return "redirect:/superadmin/locations";
        }
        try {
            locationService.deleteById(id);
        } catch (DataIntegrityViolationException e) {
            // ssts_classrooms.location_id is ON DELETE RESTRICT, so a site that
            // still has rooms cannot be deleted. Deactivating it (is_active plus
            // an end date) is the intended answer instead.
            redirect.addFlashAttribute("error",
                    "That location still has classrooms. Deactivate it instead of deleting it.");
            return "redirect:/superadmin/locations";
        }
        redirect.addFlashAttribute("message", "Location deleted.");
        return "redirect:/superadmin/locations";
    }

    /**
     * Copies every form-owned field. Both create and update funnel through the
     * list here -- adding a field in two places is how they drift apart.
     * {@code id}, {@code createdAt} and {@code updatedAt} are deliberately not
     * copied: they are server-owned.
     */
    private void copyFields(SstsLocation target, SstsLocation form) {
        target.setName(form.getName());
        target.setStartDate(form.getStartDate());
        target.setEndDate(form.getEndDate());
        target.setStreet(form.getStreet());
        target.setCity(form.getCity());
        target.setState(form.getState());
        target.setZip(form.getZip());
        target.setPhone1(form.getPhone1());
        target.setPhone2(form.getPhone2());
        target.setFacilityPoc(form.getFacilityPoc());
        target.setIsActive(form.isIsActive());
    }

    /**
     * @return a message describing the first problem, or {@code null} when the
     *         location may be saved. Every rule here mirrors a real constraint in
     *         sql/schema.sql; validating in Java is not redundant with the CHECK,
     *         because without it a rejected value becomes a bare 500.
     */
    private String validationError(SstsLocation location) {
        if (isBlank(location.getName()) || isBlank(location.getStreet())
                || isBlank(location.getCity()) || isBlank(location.getState())
                || isBlank(location.getZip()) || isBlank(location.getPhone1())
                || isBlank(location.getFacilityPoc())) {
            return REQUIRED_MESSAGE;
        }
        if (location.getPhone1().length() > 20 || !PHONE.matcher(location.getPhone1()).matches()) {
            return "Primary phone must be 7 to 25 characters using digits and + ( ) . - only.";
        }
        if (!isBlank(location.getPhone2())
                && (location.getPhone2().length() > 20 || !PHONE.matcher(location.getPhone2()).matches())) {
            return "Secondary phone must be 7 to 25 characters using digits and + ( ) . - only.";
        }
        if (location.getStartDate() == null) {
            return "Start date is required.";
        }
        if (location.getEndDate() != null && location.getEndDate().isBefore(location.getStartDate())) {
            return "End date cannot be before the start date.";
        }
        // chk_ssts_locations_active_consistent: a retired site is expressed by an
        // end date, so "not active" and "no end date" cannot both be true.
        if (!location.isIsActive() && location.getEndDate() == null) {
            return "A location can only be deactivated by giving it an end date.";
        }
        if (location.getName().length() > 100 || location.getState().length() > 50
                || location.getZip().length() > 20 || location.getFacilityPoc().length() > 120) {
            return "One of the fields is longer than its column allows.";
        }
        return null;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}