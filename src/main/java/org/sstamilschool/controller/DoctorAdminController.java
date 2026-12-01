package org.sstamilschool.controller;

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

import org.sstamilschool.model.SstsDoctor;
import org.sstamilschool.service.DoctorService;

/**
 * Super-admin CRUD for the ssts_doctors table, under the /superadmin/** URL space.
 * Protected by SecurityConfig's
 * .requestMatchers("/superadmin/**").hasRole("SUPER_ADMIN") plus the per-module
 * feature-flag gate, and by @PreAuthorize here as defense in depth -- the same
 * shape RoleAdminController and the other eight modules use.
 *
 * <p>A doctor is the emergency-contact roster, referenced by
 * ssts_students.doctor_id ON DELETE SET NULL. Deleting a doctor therefore UNLINKS
 * the students rather than deleting them, but schema.sql records the intent that a
 * doctor stays on the roster and is deactivated (is_active = false) instead;
 * delete is still offered, because a wrong roster row should be removable.
 *
 * <p>Two booleans are read as separate {@code @RequestParam}s rather than bound
 * from the entity, and that is load-bearing: an unchecked checkbox is simply
 * ABSENT from the POST, so binding them off the entity would make it impossible
 * to ever turn either flag OFF. defaultValue = "false" makes the absent case the
 * normal "off" answer.
 */
@Controller
@RequestMapping("/superadmin/doctors")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class DoctorAdminController {

    /** ssts_doctors.name is character varying(60); re-checked because maxlength is client-side only. */
    static final int MAX_NAME_LENGTH = 60;
    /** ssts_doctors.phone is character varying(20); the CHECK itself allows up to 25 characters. */
    static final int MAX_PHONE_LENGTH = 20;

    private final DoctorService doctorService;

    public DoctorAdminController(DoctorService doctorService) {
        this.doctorService = doctorService;
    }

    /**
     * Mass-assignment deny-list. The form object is the bound SstsDoctor entity, so
     * without this a client can post id/createdAt/updatedAt and have them bound
     * even though the form never renders them. The update handler independently
     * loads the stored row and copies fields onto it, so both layers are
     * intentional.
     */
    @InitBinder("doctor")
    void denyImmutableFields(WebDataBinder binder) {
        binder.setDisallowedFields("id", "createdAt", "updatedAt");
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("doctors", doctorService.findAll());
        return "superadmin/doctors/list";
    }

    @GetMapping("/new")
    public String newDoctor(Model model) {
        model.addAttribute("doctor", new SstsDoctor());
        return "superadmin/doctors/form";
    }

    @PostMapping
    public String create(@ModelAttribute("doctor") SstsDoctor doctor,
                         @RequestParam(name = "engageIfEmergency", defaultValue = "false") boolean engageIfEmergency,
                         @RequestParam(name = "isActive", defaultValue = "false") boolean active,
                         RedirectAttributes redirect) {
        String problem = validate(doctor);
        if (problem != null) {
            redirect.addFlashAttribute("error", problem);
            return "redirect:/superadmin/doctors/new";
        }
        doctor.setEngageIfEmergency(engageIfEmergency);
        doctor.setIsActive(active);
        try {
            doctorService.save(doctor);
        } catch (DataIntegrityViolationException e) {
            // uq_ssts_doctors_name UNIQUE (name) and chk_ssts_doctors_phone are
            // invisible above this layer. Translated to the same friendly message
            // instead of a raw 500.
            redirect.addFlashAttribute("error",
                    "That doctor could not be saved: the name is already on the roster, or the phone number is not in "
                            + "the accepted 7-25 character format.");
            return "redirect:/superadmin/doctors/new";
        }
        redirect.addFlashAttribute("message", "Doctor created.");
        return "redirect:/superadmin/doctors";
    }

    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model) {
        Optional<SstsDoctor> existing = doctorService.findById(id);
        if (existing.isEmpty()) {
            // A missing row is "not found", not a 404 -- the roles module answers
            // the same way.
            return "redirect:/superadmin/doctors";
        }
        model.addAttribute("doctor", existing.get());
        return "superadmin/doctors/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @ModelAttribute("doctor") SstsDoctor form,
                         @RequestParam(name = "engageIfEmergency", defaultValue = "false") boolean engageIfEmergency,
                         @RequestParam(name = "isActive", defaultValue = "false") boolean active,
                         RedirectAttributes redirect) {
        Optional<SstsDoctor> existing = doctorService.findById(id);
        if (existing.isEmpty()) {
            return "redirect:/superadmin/doctors";
        }
        String problem = validate(form);
        if (problem != null) {
            redirect.addFlashAttribute("error", problem);
            return "redirect:/superadmin/doctors/" + id + "/edit";
        }
        // Copy onto the STORED row, never save the bound form object: that keeps
        // id and createdAt authoritative no matter what the POST carried.
        SstsDoctor doctor = existing.get();
        doctor.setName(form.getName().trim());
        doctor.setPhone(form.getPhone().trim());
        doctor.setEngageIfEmergency(engageIfEmergency);
        doctor.setIsActive(active);
        try {
            doctorService.save(doctor);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "That doctor could not be saved: the name is already on the roster, or the phone number is not in "
                            + "the accepted 7-25 character format.");
            return "redirect:/superadmin/doctors/" + id + "/edit";
        }
        redirect.addFlashAttribute("message", "Doctor updated.");
        return "redirect:/superadmin/doctors";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        if (doctorService.findById(id).isEmpty()) {
            redirect.addFlashAttribute("error", "Doctor not found.");
            return "redirect:/superadmin/doctors";
        }
        try {
            // ssts_students.doctor_id is ON DELETE SET NULL, so this unlinks rather
            // than deleting a child's record. The pre-check exists purely so a
            // missing row gets a readable message.
            doctorService.deleteById(id);
        } catch (EmptyResultDataAccessException e) {
            redirect.addFlashAttribute("error", "Doctor not found.");
            return "redirect:/superadmin/doctors";
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "That doctor is still referenced and cannot be deleted. Deactivate it instead.");
            return "redirect:/superadmin/doctors";
        }
        redirect.addFlashAttribute("message", "Doctor deleted.");
        return "redirect:/superadmin/doctors";
    }

    /** Returns a human-readable problem, or null when the entity is acceptable. */
    private String validate(SstsDoctor doctor) {
        if (doctor.getName() == null || doctor.getName().isBlank()) {
            return "Name is required.";
        }
        if (doctor.getName().trim().length() > MAX_NAME_LENGTH) {
            return "Name must be " + MAX_NAME_LENGTH + " characters or fewer.";
        }
        if (doctor.getPhone() == null || doctor.getPhone().isBlank()) {
            return "Phone is required.";
        }
        if (doctor.getPhone().trim().length() > MAX_PHONE_LENGTH) {
            return "Phone must be " + MAX_PHONE_LENGTH + " characters or fewer.";
        }
        return null;
    }
}