package org.sstamilschool.controller;

import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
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

import org.sstamilschool.model.SstsAttendanceEntry;
import org.sstamilschool.model.SstsAttendanceReason;
import org.sstamilschool.model.SstsAttendanceSession;
import org.sstamilschool.model.SstsAttendanceStatus;
import org.sstamilschool.model.SstsStudent;
import org.sstamilschool.model.SstsUser;
import org.sstamilschool.service.AttendanceService;
import org.sstamilschool.service.AttendanceReasonService;
import org.sstamilschool.service.AttendanceStatusService;
import org.sstamilschool.service.SectionService;
import org.sstamilschool.service.StudentService;

/**
 * Super-admin CRUD for {@code ssts_attendance_entries}, under the
 * /superadmin/** URL space. Protected by SecurityConfig's
 * .requestMatchers("/superadmin/**").hasRole("SUPER_ADMIN") and @PreAuthorize
 * here as defense in depth.
 *
 * <p>An entry is the actual per-student mark for a session. The audit log of
 * every edit lives in {@code ssts_attendance_audit} and is maintained by
 * {@link AttendanceService}; there is no separate audit controller.
 *
 * <p>UNCACHED, like {@link AttendanceService} itself: an entry is correctness-
 * critical state a teacher enters during a lesson, so a TTL staleness window
 * is not acceptable.
 *
 * <p><b>Associations post as plain ids, not bound entities.</b> The form
 * object is the SstsAttendanceEntry entity, so binding {@code session.id}
 * directly would build a detached stub carrying only an identifier -- and the
 * reference has to be re-resolved through the matching service anyway. Each
 * FK is therefore on the binder deny-list and overwritten from the resolved
 * row before the save, so a crafted param cannot smuggle in a different row.
 *
 * <p>{@code recordedBy} and {@code recordedAt} are server-owned: the column
 * is NOT NULL and records who marked the attendance. They are denied on the
 * binder and set from the signed-in principal / system clock inside the
 * handler, following the test-scores module's {@code recorder()} precedent.
 */
@Controller
@RequestMapping("/superadmin/attendance-entries")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class AttendanceEntryAdminController {

    private static final String REJECTED_MESSAGE =
            "That attendance entry was rejected by the database. A student can only "
                    + "have one entry per session, and session/student/status are all required.";

    private static final String NO_SUCH_SESSION = "Session is required and must exist.";
    private static final String NO_SUCH_STUDENT = "Student is required and must exist.";
    private static final String NO_SUCH_STATUS = "Status is required and must exist.";
    private static final String NO_SUCH_REASON = "The chosen reason no longer exists.";

    private final AttendanceService attendanceService;
    private final StudentService studentService;
    private final AttendanceStatusService attendanceStatusService;
    private final AttendanceReasonService attendanceReasonService;

    public AttendanceEntryAdminController(AttendanceService attendanceService,
            StudentService studentService, AttendanceStatusService attendanceStatusService,
            AttendanceReasonService attendanceReasonService) {
        this.attendanceService = attendanceService;
        this.studentService = studentService;
        this.attendanceStatusService = attendanceStatusService;
        this.attendanceReasonService = attendanceReasonService;
    }

    @InitBinder("entry")
    void denyImmutableFields(WebDataBinder binder) {
        binder.setDisallowedFields("id", "createdAt", "updatedAt", "session", "student", "status", "reason",
                "recordedBy", "recordedAt");
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("entries", attendanceService.findAllEntries());
        return "superadmin/attendance-entries/list";
    }

    @GetMapping("/new")
    public String newEntry(Model model) {
        model.addAttribute(FORM_ATTRIBUTE, new SstsAttendanceEntry());
        populateFormChoices(model);
        return "superadmin/attendance-entries/form";
    }

    @PostMapping
    public String create(@ModelAttribute("entry") SstsAttendanceEntry entry,
                         @RequestParam(name = "sessionId", required = false) Long sessionId,
                         @RequestParam(name = "studentId", required = false) Long studentId,
                         @RequestParam(name = "statusId", required = false) Long statusId,
                         @RequestParam(name = "reasonId", required = false) Long reasonId,
                         @RequestParam(name = "isExcused", required = false) String isExcused,
                         @RequestParam(name = "parentNotified", required = false) String parentNotified,
                         RedirectAttributes redirect) {
        String error = validateAndResolve(entry, sessionId, studentId, statusId, reasonId, isExcused, parentNotified);
        if (error == null) {
            stampRecordedBy(entry);
            try {
                attendanceService.saveEntry(entry);
            } catch (DataIntegrityViolationException e) {
                error = REJECTED_MESSAGE;
            }
        }
        if (error != null) {
            redirect.addFlashAttribute("error", error);
            return "redirect:/superadmin/attendance-entries/new";
        }
        redirect.addFlashAttribute("message", "Attendance entry created.");
        return "redirect:/superadmin/attendance-entries";
    }

    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model) {
        SstsAttendanceEntry entry = attendanceService.findEntryById(id).orElse(null);
        if (entry == null) {
            return "redirect:/superadmin/attendance-entries";
        }
        model.addAttribute(FORM_ATTRIBUTE, entry);
        populateFormChoices(model);
        return "superadmin/attendance-entries/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @ModelAttribute("entry") SstsAttendanceEntry form,
                         @RequestParam(name = "sessionId", required = false) Long sessionId,
                         @RequestParam(name = "studentId", required = false) Long studentId,
                         @RequestParam(name = "statusId", required = false) Long statusId,
                         @RequestParam(name = "reasonId", required = false) Long reasonId,
                         @RequestParam(name = "isExcused", required = false) String isExcused,
                         @RequestParam(name = "parentNotified", required = false) String parentNotified,
                         RedirectAttributes redirect) {
        SstsAttendanceEntry existing = attendanceService.findEntryById(id).orElse(null);
        if (existing == null) {
            redirect.addFlashAttribute("error", "Attendance entry not found.");
            return "redirect:/superadmin/attendance-entries";
        }
        String error = validateAndResolve(form, sessionId, studentId, statusId, reasonId, isExcused, parentNotified);
        if (error == null) {
            form.setId(id);
            form.setCreatedAt(existing.getCreatedAt());
            form.setRecordedBy(existing.getRecordedBy());
            form.setRecordedAt(existing.getRecordedAt());
            try {
                attendanceService.saveEntry(form);
            } catch (DataIntegrityViolationException e) {
                error = REJECTED_MESSAGE;
            }
        }
        if (error != null) {
            redirect.addFlashAttribute("error", error);
            return "redirect:/superadmin/attendance-entries/" + id + "/edit";
        }
        redirect.addFlashAttribute("message", "Attendance entry updated.");
        return "redirect:/superadmin/attendance-entries";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        boolean deleted = attendanceService.deleteEntryById(id);
        redirect.addFlashAttribute(
                deleted ? "message" : "error",
                deleted ? "Attendance entry deleted." : "Attendance entry not found.");
        return "redirect:/superadmin/attendance-entries";
    }

    private String validateAndResolve(SstsAttendanceEntry entry, Long sessionId, Long studentId, Long statusId,
                                      Long reasonId, String isExcused, String parentNotified) {
        if (sessionId == null) {
            return NO_SUCH_SESSION;
        }
        SstsAttendanceSession session = attendanceService.findSessionById(sessionId).orElse(null);
        if (session == null) {
            return NO_SUCH_SESSION;
        }
        entry.setSession(session);

        if (studentId == null) {
            return NO_SUCH_STUDENT;
        }
        SstsStudent student = studentService.findById(studentId).orElse(null);
        if (student == null) {
            return NO_SUCH_STUDENT;
        }
        entry.setStudent(student);

        if (statusId == null) {
            return NO_SUCH_STATUS;
        }
        SstsAttendanceStatus status = attendanceStatusService.findById(statusId).orElse(null);
        if (status == null) {
            return NO_SUCH_STATUS;
        }
        entry.setStatus(status);

        if (reasonId != null) {
            SstsAttendanceReason reason = attendanceReasonService.findById(reasonId).orElse(null);
            if (reason == null) {
                return NO_SUCH_REASON;
            }
            entry.setReason(reason);
        } else {
            entry.setReason(null);
        }

        entry.setIsExcused(isExcused != null);
        entry.setParentNotified(parentNotified != null);
        return null;
    }

    private void stampRecordedBy(SstsAttendanceEntry entry) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof SstsUser user) {
            entry.setRecordedBy(user);
        }
        if (entry.getRecordedAt() == null) {
            entry.setRecordedAt(java.time.LocalDateTime.now());
        }
    }

    private void populateFormChoices(Model model) {
        model.addAttribute("sessions", attendanceService.findAllSessions());
        model.addAttribute("students", studentService.findAll());
        model.addAttribute("statuses", attendanceStatusService.findAll());
        model.addAttribute("reasons", attendanceReasonService.findAll());
    }

    private static final String FORM_ATTRIBUTE = "entry";
}
