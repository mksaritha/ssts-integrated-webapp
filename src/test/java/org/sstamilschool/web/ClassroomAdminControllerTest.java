package org.sstamilschool.web;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import org.sstamilschool.controller.ClassroomAdminController;
import org.sstamilschool.model.SstsClassroom;
import org.sstamilschool.model.SstsLocation;
import org.sstamilschool.service.ClassroomService;
import org.sstamilschool.service.FeatureFlagService;
import org.sstamilschool.service.LocationService;
import org.sstamilschool.util.SchoolTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * Mirrors DoctorAdminControllerTest / RoleAdminControllerTest for the
 * /superadmin/classrooms module. TestSecurityConfig permitAll's every URL, so
 * the real SecurityConfig filter chain is not exercised here -- @PreAuthorize on
 * the controller still denies anonymous and non-super-admin users (the
 * saved-request redirect lives in the real filter chain, verified elsewhere).
 *
 * <p>@WebMvcTest RENDERS the real Thymeleaf templates, so the content assertions
 * below are what prove the list and form markup actually resolve -- including the
 * Active column, whose property name (isActive) comes from SstsClassroom's
 * isIsActive() accessor, and the location {@code <option>} list driven by
 * {@code th:each} over the locations model attribute.
 *
 * <p>No date is hardcoded against a fixed instant: the two date assertions go
 * through SchoolTime.today(), so they cannot drift with the machine's timezone.
 */
@WebMvcTest(ClassroomAdminController.class)
@Import(TestSecurityConfig.class)
class ClassroomAdminControllerTest {

    @Autowired MockMvc mvc;

    // Loaded because CommonModelAdvice (a @ControllerAdvice) is in every slice.
    @MockitoBean FeatureFlagService featureFlagService;

    @MockitoBean ClassroomService classroomService;

    @MockitoBean LocationService locationService;

    private SstsLocation campus;
    private SstsClassroom room;

    @BeforeEach
    void setup() {
        FeatureFlagTestSupport.allReleased(featureFlagService);

        campus = new SstsLocation();
        campus.setId(3L);
        campus.setName("Dunwoody Campus");

        room = new SstsClassroom();
        room.setId(7L);
        room.setName("Room 1");
        room.setSize(24);
        room.setStartDate(LocalDate.of(2026, 8, 1));
        room.setEndDate(null);
        room.setLocation(campus);
        room.setIsActive(true);
        room.setCreatedAt(LocalDateTime.of(2026, 7, 1, 9, 0));

        when(classroomService.findAll()).thenReturn(List.of(room));
        when(classroomService.findById(7L)).thenReturn(Optional.of(room));
        when(classroomService.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(locationService.findAll()).thenReturn(List.of(campus));
        when(locationService.findById(3L)).thenReturn(Optional.of(campus));
    }

    @Test void listRequiresAuthentication() throws Exception {
        mvc.perform(get("/superadmin/classrooms"))
                .andExpect(status().isForbidden());
    }

    @Test void nonSuperAdminGetsForbidden() throws Exception {
        mvc.perform(get("/superadmin/classrooms").with(user("parent1").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test void listRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/classrooms").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/classrooms/list"))
                .andExpect(content().string(containsString("Room 1")))
                .andExpect(content().string(containsString(">24<")))
                // The Location column walked the LAZY ManyToOne, and the Active
                // column resolved the isIsActive() accessor to "Active".
                .andExpect(content().string(containsString("Dunwoody Campus")))
                .andExpect(content().string(containsString(">Active<")))
                .andExpect(content().string(containsString("+ New classroom")))
                .andExpect(content().string(containsString("/js/inline-delete.js")));
    }

    @Test void listRendersTheEmptyState() throws Exception {
        when(classroomService.findAll()).thenReturn(List.of());

        mvc.perform(get("/superadmin/classrooms").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No classrooms yet. Create the first one.")));
    }

    @Test void newFormRendersForSuperAdminWithTheLocationOptions() throws Exception {
        mvc.perform(get("/superadmin/classrooms/new").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/classrooms/form"))
                .andExpect(content().string(containsString("New classroom")))
                .andExpect(content().string(containsString("maxlength=\"60\"")))
                .andExpect(content().string(containsString("min=\"1\"")))
                // th:each over ${locations} reached the template, and the select is
                // named locationId because the id is re-resolved server-side.
                .andExpect(content().string(containsString("name=\"locationId\"")))
                .andExpect(content().string(containsString("Dunwoody Campus")));
    }

    @Test void editFormRendersTheStoredRowAndMarksItsLocationSelected() throws Exception {
        mvc.perform(get("/superadmin/classrooms/7/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/classrooms/form"))
                .andExpect(content().string(containsString("Edit classroom")))
                .andExpect(content().string(containsString("Room 1")))
                .andExpect(content().string(containsString("Save changes")))
                // th:selected matched classroom.location.id against loc.id.
                .andExpect(content().string(containsString("selected")));
    }

    @Test void editOfAnUnknownIdRedirectsToTheList() throws Exception {
        when(classroomService.findById(404L)).thenReturn(Optional.empty());

        mvc.perform(get("/superadmin/classrooms/404/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/classrooms"));
    }

    @Test void createWithValidDataRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/classrooms")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Room 2")
                        .param("size", "16")
                        .param("locationId", "3")
                        .param("startDate", "2026-08-01")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/classrooms"))
                .andExpect(flash().attribute("message", "Classroom created."));

        var captor = ArgumentCaptor.forClass(SstsClassroom.class);
        verify(classroomService).save(captor.capture());
        SstsClassroom saved = captor.getValue();
        assertThat(saved.getName()).isEqualTo("Room 2");
        assertThat(saved.getSize()).isEqualTo(16);
        assertThat(saved.getStartDate()).isEqualTo(LocalDate.of(2026, 8, 1));
        assertThat(saved.getEndDate()).isNull();
        assertThat(saved.isIsActive()).isTrue();
        // The plain locationId was re-resolved into a managed entity rather than
        // left as a transient stub carrying only an id.
        assertThat(saved.getLocation()).isSameAs(campus);
    }

    @Test void createTrimsTheName() throws Exception {
        mvc.perform(post("/superadmin/classrooms")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "  Room 2  ")
                        .param("size", "16")
                        .param("locationId", "3")
                        .param("startDate", "2026-08-01")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection());

        var captor = ArgumentCaptor.forClass(SstsClassroom.class);
        verify(classroomService).save(captor.capture());
        assertThat(captor.getValue().getName()).isEqualTo("Room 2");
    }

    @Test void createDefaultsABlankStartDateToTheSchoolDay() throws Exception {
        // ssts_classrooms.start_date is NOT NULL, so a blank box must not reach
        // the INSERT. SchoolTime, not LocalDate.now(): the app runs UTC while the
        // school is US Eastern.
        mvc.perform(post("/superadmin/classrooms")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Room 2")
                        .param("size", "16")
                        .param("locationId", "3")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection());

        var captor = ArgumentCaptor.forClass(SstsClassroom.class);
        verify(classroomService).save(captor.capture());
        assertThat(captor.getValue().getStartDate()).isEqualTo(SchoolTime.today());
    }

    @Test void createTreatsAnUncheckedIsActiveAsFalse() throws Exception {
        // An unchecked checkbox is ABSENT from the POST. Leaving the entity field
        // at its Java default (true) would make "deactivate" silently do nothing.
        mvc.perform(post("/superadmin/classrooms")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Room 2")
                        .param("size", "16")
                        .param("locationId", "3")
                        .param("startDate", "2026-08-01")
                        .param("endDate", "2027-05-31"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("message", "Classroom created."));

        var captor = ArgumentCaptor.forClass(SstsClassroom.class);
        verify(classroomService).save(captor.capture());
        assertThat(captor.getValue().isIsActive()).isFalse();
    }

    @Test void createWithABlankNameRedirectsWithError() throws Exception {
        mvc.perform(post("/superadmin/classrooms")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "   ")
                        .param("size", "16")
                        .param("locationId", "3"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/classrooms/new"))
                .andExpect(flash().attribute("error", "Classroom name is required."));

        verify(classroomService, never()).save(any());
    }

    @Test void createRefusesAnOverlongName() throws Exception {
        // maxlength is client-side only, so the column limit is re-checked server-side.
        mvc.perform(post("/superadmin/classrooms")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "x".repeat(61))
                        .param("size", "16")
                        .param("locationId", "3"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/classrooms/new"))
                .andExpect(flash().attribute("error", "Classroom name must be 60 characters or fewer."));

        verify(classroomService, never()).save(any());
    }

    @Test void createWithAMissingSizeRedirectsWithError() throws Exception {
        mvc.perform(post("/superadmin/classrooms")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Room 2")
                        .param("locationId", "3"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/classrooms/new"))
                .andExpect(flash().attribute("error", "Capacity must be at least 1."));

        verify(classroomService, never()).save(any());
    }

    @Test void createRefusesAZeroCapacity() throws Exception {
        // chk_ssts_classrooms_size is size > 0, so this would otherwise be a bare 500.
        mvc.perform(post("/superadmin/classrooms")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Room 2")
                        .param("size", "0")
                        .param("locationId", "3"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/classrooms/new"))
                .andExpect(flash().attribute("error", "Capacity must be at least 1."));

        verify(classroomService, never()).save(any());
    }

    @Test void createWithNoLocationRedirectsWithError() throws Exception {
        mvc.perform(post("/superadmin/classrooms")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Room 2")
                        .param("size", "16"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/classrooms/new"))
                .andExpect(flash().attribute("error", "Please choose a location."));

        verify(classroomService, never()).save(any());
    }

    @Test void createWithAVanishedLocationRedirectsWithError() throws Exception {
        when(locationService.findById(99L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/classrooms")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Room 2")
                        .param("size", "16")
                        .param("locationId", "99"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/classrooms/new"))
                .andExpect(flash().attribute("error", "That location no longer exists. Please choose another."));

        verify(classroomService, never()).save(any());
    }

    @Test void createRefusesAnEndDateBeforeTheStartDate() throws Exception {
        // chk_ssts_classrooms_dates would otherwise reject it at INSERT.
        mvc.perform(post("/superadmin/classrooms")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Room 2")
                        .param("size", "16")
                        .param("locationId", "3")
                        .param("startDate", "2026-08-01")
                        .param("endDate", "2026-07-31"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/classrooms/new"))
                .andExpect(flash().attribute("error", "The end date cannot be before the start date."));

        verify(classroomService, never()).save(any());
    }

    @Test void createRefusesDeactivationWithoutAnEndDate() throws Exception {
        // chk_ssts_classrooms_active_consistent: is_active OR end_date IS NOT NULL.
        mvc.perform(post("/superadmin/classrooms")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Room 2")
                        .param("size", "16")
                        .param("locationId", "3")
                        .param("startDate", "2026-08-01"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/classrooms/new"))
                .andExpect(flash().attribute("error",
                        "A deactivated classroom needs an end date. Add one, or leave the classroom active."));

        verify(classroomService, never()).save(any());
    }

    @Test void createSurfacesADuplicateNameAsAFlashError() throws Exception {
        // uq_ssts_classrooms_location_name is unique on (location_id, name), and
        // no pre-count can see a concurrent insert, so the DB violation is the
        // guarantee and this is the readable message.
        when(classroomService.save(any()))
                .thenThrow(new DataIntegrityViolationException("duplicate key value"));

        mvc.perform(post("/superadmin/classrooms")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Room 1")
                        .param("size", "24")
                        .param("locationId", "3")
                        .param("startDate", "2026-08-01")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/classrooms/new"))
                .andExpect(flash().attribute("error",
                        "That classroom name is already used at this location. Names are unique within a location."));
    }

    @Test void updateCopiesOntoTheStoredRow() throws Exception {
        mvc.perform(post("/superadmin/classrooms/7")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Room 1A")
                        .param("size", "30")
                        .param("locationId", "3")
                        .param("startDate", "2026-08-01")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/classrooms"))
                .andExpect(flash().attribute("message", "Classroom updated."));

        var captor = ArgumentCaptor.forClass(SstsClassroom.class);
        verify(classroomService).save(captor.capture());
        SstsClassroom saved = captor.getValue();
        assertThat(saved.getId()).as("id must come from the path, not the body").isEqualTo(7L);
        assertThat(saved.getName()).isEqualTo("Room 1A");
        assertThat(saved.getSize()).isEqualTo(30);
        assertThat(saved.isIsActive()).isTrue();
        assertThat(saved.getLocation()).isSameAs(campus);
    }

    @Test void updateRejectsAClientSuppliedIdAndCreatedAt() throws Exception {
        // The @InitBinder("classroom") deny-list covers id/createdAt/updatedAt, and
        // the handler copies onto the STORED row, so neither can be retargeted.
        mvc.perform(post("/superadmin/classrooms/7")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("id", "999")
                        .param("createdAt", "2001-01-01T00:00:00")
                        .param("name", "Room 1A")
                        .param("size", "30")
                        .param("locationId", "3")
                        .param("startDate", "2026-08-01")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/classrooms"));

        var captor = ArgumentCaptor.forClass(SstsClassroom.class);
        verify(classroomService).save(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(7L);
        assertThat(captor.getValue().getCreatedAt()).isEqualTo(LocalDateTime.of(2026, 7, 1, 9, 0));
    }

    @Test void updateCanMoveTheRoomToAnotherLocation() throws Exception {
        SstsLocation annex = new SstsLocation();
        annex.setId(4L);
        annex.setName("Chamblee Annex");
        when(locationService.findById(4L)).thenReturn(Optional.of(annex));

        mvc.perform(post("/superadmin/classrooms/7")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Room 1")
                        .param("size", "24")
                        .param("locationId", "4")
                        .param("startDate", "2026-08-01")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/classrooms"));

        var captor = ArgumentCaptor.forClass(SstsClassroom.class);
        verify(classroomService).save(captor.capture());
        assertThat(captor.getValue().getLocation()).isSameAs(annex);
    }

    @Test void updateRetiresTheRoomWhenItIsDeactivated() throws Exception {
        mvc.perform(post("/superadmin/classrooms/7")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Room 1")
                        .param("size", "24")
                        .param("locationId", "3")
                        .param("startDate", "2026-08-01")
                        .param("endDate", "2027-05-31"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/classrooms"));

        var captor = ArgumentCaptor.forClass(SstsClassroom.class);
        verify(classroomService).save(captor.capture());
        assertThat(captor.getValue().isIsActive()).isFalse();
        assertThat(captor.getValue().getEndDate()).isEqualTo(LocalDate.of(2027, 5, 31));
    }

    @Test void updateWithABlankNameReturnsToTheFormWithAnError() throws Exception {
        mvc.perform(post("/superadmin/classrooms/7")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "")
                        .param("size", "24")
                        .param("locationId", "3"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/classrooms/7/edit"))
                .andExpect(flash().attribute("error", "Classroom name is required."));

        verify(classroomService, never()).save(any());
    }

    @Test void updateRefusesDeactivationWithoutAnEndDate() throws Exception {
        mvc.perform(post("/superadmin/classrooms/7")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Room 1")
                        .param("size", "24")
                        .param("locationId", "3")
                        .param("startDate", "2026-08-01"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/classrooms/7/edit"))
                .andExpect(flash().attributeExists("error"));

        verify(classroomService, never()).save(any());
    }

    @Test void updateOfAnUnknownIdRedirectsToTheList() throws Exception {
        when(classroomService.findById(404L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/classrooms/404")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Ghost")
                        .param("size", "10")
                        .param("locationId", "3"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/classrooms"));

        verify(classroomService, never()).save(any());
    }

    @Test void deleteRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/classrooms/7/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/classrooms"))
                .andExpect(flash().attribute("message", "Classroom deleted."));

        verify(classroomService).deleteById(eq(7L));
    }

    @Test void deleteOfAnUnknownIdReportsNotFoundAndDeletesNothing() throws Exception {
        when(classroomService.findById(404L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/classrooms/404/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/classrooms"))
                .andExpect(flash().attribute("error", "Classroom not found."));

        verify(classroomService, never()).deleteById(any());
    }

    @Test void deleteSurfacesAConstraintViolationAsAFlashError() throws Exception {
        // fk_ssts_grades_classroom is ON DELETE RESTRICT: a room a grade is
        // assigned to cannot vanish, so point the admin at deactivation.
        Mockito.doThrow(new DataIntegrityViolationException("still referenced"))
                .when(classroomService).deleteById(7L);

        mvc.perform(post("/superadmin/classrooms/7/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/classrooms"))
                .andExpect(flash().attributeExists("error"));
    }
}