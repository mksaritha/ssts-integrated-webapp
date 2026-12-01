package org.sstamilschool.web;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import org.sstamilschool.controller.DoctorAdminController;
import org.sstamilschool.model.SstsDoctor;
import org.sstamilschool.service.DoctorService;
import org.sstamilschool.service.FeatureFlagService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
 * Mirrors RoleAdminControllerTest for the /superadmin/doctors module.
 * TestSecurityConfig permitAll's every URL, so the real SecurityConfig filter chain
 * is not exercised here -- @PreAuthorize on the controller still denies anonymous
 * and non-super-admin users (the saved-request redirect lives in the real filter
 * chain, verified elsewhere).
 *
 * <p>@WebMvcTest RENDERS the real Thymeleaf templates, so the content assertions
 * below are what prove the list and form markup actually resolve -- including the
 * two boolean columns, whose property names (engageIfEmergency, isActive) come from
 * SstsDoctor's isEngageIfEmergency()/isIsActive() accessors.
 */
@WebMvcTest(DoctorAdminController.class)
@Import(TestSecurityConfig.class)
class DoctorAdminControllerTest {

    @Autowired MockMvc mvc;

    // Loaded because CommonModelAdvice (a @ControllerAdvice) is in every slice.
    @MockitoBean FeatureFlagService featureFlagService;

    @MockitoBean DoctorService doctorService;

    @BeforeEach
    void setup() {
        FeatureFlagTestSupport.allReleased(featureFlagService);

        SstsDoctor doctor = new SstsDoctor();
        doctor.setId(7L);
        doctor.setName("Dr. Meenakshi Raman");
        doctor.setPhone("+1 678-555-0142");
        doctor.setEngageIfEmergency(true);
        doctor.setIsActive(true);

        Mockito.when(doctorService.findAll()).thenReturn(List.of(doctor));
        Mockito.when(doctorService.findById(7L)).thenReturn(Optional.of(doctor));
        Mockito.when(doctorService.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test void listRequiresAuthentication() throws Exception {
        mvc.perform(get("/superadmin/doctors"))
                .andExpect(status().isForbidden());
    }

    @Test void nonSuperAdminGetsForbidden() throws Exception {
        mvc.perform(get("/superadmin/doctors").with(user("parent1").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test void listRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/doctors").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/doctors/list"))
                .andExpect(content().string(containsString("Dr. Meenakshi Raman")))
                .andExpect(content().string(containsString("+1 678-555-0142")))
                // The Emergency column resolved engageIfEmergency -> "Yes", and the
                // Active column resolved isActive -> "Active".
                .andExpect(content().string(containsString(">Yes<")))
                .andExpect(content().string(containsString(">Active<")))
                .andExpect(content().string(containsString("+ New doctor")))
                .andExpect(content().string(containsString("/js/inline-delete.js")));
    }

    @Test void listRendersTheEmptyState() throws Exception {
        Mockito.when(doctorService.findAll()).thenReturn(List.of());

        mvc.perform(get("/superadmin/doctors").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No doctors yet. Create the first one.")));
    }

    @Test void newFormRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/doctors/new").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/doctors/form"))
                .andExpect(content().string(containsString("New doctor")))
                .andExpect(content().string(containsString("Engage in an emergency")))
                .andExpect(content().string(containsString("maxlength=\"60\"")))
                .andExpect(content().string(containsString("maxlength=\"20\"")));
    }

    @Test void editFormRendersTheStoredRow() throws Exception {
        mvc.perform(get("/superadmin/doctors/7/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/doctors/form"))
                .andExpect(content().string(containsString("Edit doctor")))
                .andExpect(content().string(containsString("Dr. Meenakshi Raman")))
                .andExpect(content().string(containsString("Save changes")));
    }

    @Test void editOfAnUnknownIdRedirectsToTheList() throws Exception {
        Mockito.when(doctorService.findById(404L)).thenReturn(Optional.empty());

        mvc.perform(get("/superadmin/doctors/404/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/doctors"));
    }

    @Test void createWithValidDataRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/doctors")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Dr. Karthik Subramanyam")
                        .param("phone", "678-555-0199")
                        .param("engageIfEmergency", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/doctors"))
                .andExpect(flash().attribute("message", "Doctor created."));

        var captor = ArgumentCaptor.forClass(SstsDoctor.class);
        Mockito.verify(doctorService).save(captor.capture());
        assertThat(captor.getValue().getName()).isEqualTo("Dr. Karthik Subramanyam");
        assertThat(captor.getValue().isEngageIfEmergency()).isTrue();
        // The isActive box was left unticked, so it is absent from the POST and
        // must still land as false rather than keeping the entity default.
        assertThat(captor.getValue().isIsActive()).isFalse();
    }

    @Test void createWithABlankNameRedirectsWithError() throws Exception {
        mvc.perform(post("/superadmin/doctors")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("phone", "678-555-0199"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/doctors/new"))
                .andExpect(flash().attribute("error", "Name is required."));

        Mockito.verify(doctorService, Mockito.never()).save(any());
    }

    @Test void createWithABlankPhoneRedirectsWithError() throws Exception {
        mvc.perform(post("/superadmin/doctors")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Dr. Karthik Subramanyam"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/doctors/new"))
                .andExpect(flash().attribute("error", "Phone is required."));

        Mockito.verify(doctorService, Mockito.never()).save(any());
    }

    @Test void createRefusesAnOverlongName() throws Exception {
        // maxlength is client-side only, so the column limit is re-checked server-side.
        mvc.perform(post("/superadmin/doctors")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "x".repeat(61))
                        .param("phone", "678-555-0199"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/doctors/new"))
                .andExpect(flash().attribute("error", "Name must be 60 characters or fewer."));

        Mockito.verify(doctorService, Mockito.never()).save(any());
    }

    @Test void createSurfacesAConstraintViolationAsAFlashError() throws Exception {
        Mockito.when(doctorService.save(any()))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("duplicate key"));

        mvc.perform(post("/superadmin/doctors")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Dr. Karthik Subramanyam")
                        .param("phone", "678-555-0199"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/doctors/new"))
                .andExpect(flash().attributeExists("error"));
    }

    @Test void updateCopiesOntoTheStoredRow() throws Exception {
        mvc.perform(post("/superadmin/doctors/7")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Dr. Meenakshi Raman")
                        .param("phone", "678-555-0111")
                        .param("engageIfEmergency", "true")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/doctors"))
                .andExpect(flash().attribute("message", "Doctor updated."));

        var captor = ArgumentCaptor.forClass(SstsDoctor.class);
        Mockito.verify(doctorService).save(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(7L);
        assertThat(captor.getValue().getPhone()).isEqualTo("678-555-0111");
        assertThat(captor.getValue().isIsActive()).isTrue();
    }

    @Test void updateCanTurnBothFlagsOff() throws Exception {
        // An unchecked checkbox is ABSENT from the POST. Both boxes unticked must
        // therefore reach the service as false, not keep the stored values.
        mvc.perform(post("/superadmin/doctors/7")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Dr. Meenakshi Raman")
                        .param("phone", "+1 678-555-0142"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/doctors"));

        var captor = ArgumentCaptor.forClass(SstsDoctor.class);
        Mockito.verify(doctorService).save(captor.capture());
        assertThat(captor.getValue().isEngageIfEmergency()).isFalse();
        assertThat(captor.getValue().isIsActive()).isFalse();
    }

    @Test void updateRejectsAClientSuppliedId() throws Exception {
        // The @InitBinder("doctor") deny-list covers id, and the handler copies onto
        // the STORED row, so a crafted id param cannot retarget the write.
        mvc.perform(post("/superadmin/doctors/7")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("id", "999")
                        .param("createdAt", "2001-01-01T00:00:00")
                        .param("name", "Dr. Meenakshi Raman")
                        .param("phone", "+1 678-555-0142")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/doctors"));

        var captor = ArgumentCaptor.forClass(SstsDoctor.class);
        Mockito.verify(doctorService).save(captor.capture());
        assertThat(captor.getValue().getId()).as("id must come from the path, not the body")
                .isEqualTo(7L);
    }

    @Test void updateOfAnUnknownIdRedirectsToTheList() throws Exception {
        Mockito.when(doctorService.findById(404L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/doctors/404")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Dr. Nobody"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/doctors"));

        Mockito.verify(doctorService, Mockito.never()).save(any());
    }

    @Test void updateWithABlankPhoneReturnsToTheFormWithAnError() throws Exception {
        mvc.perform(post("/superadmin/doctors/7")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Dr. Meenakshi Raman"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/doctors/7/edit"))
                .andExpect(flash().attribute("error", "Phone is required."));

        Mockito.verify(doctorService, Mockito.never()).save(any());
    }

    @Test void deleteRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/doctors/7/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/doctors"))
                .andExpect(flash().attribute("message", "Doctor deleted."));

        Mockito.verify(doctorService).deleteById(eq(7L));
    }

    @Test void deleteOfAnUnknownIdReportsNotFoundAndDeletesNothing() throws Exception {
        Mockito.when(doctorService.findById(404L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/doctors/404/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/doctors"))
                .andExpect(flash().attribute("error", "Doctor not found."));

        Mockito.verify(doctorService, Mockito.never()).deleteById(any());
    }

    @Test void deleteSurfacesAConstraintViolationAsAFlashError() throws Exception {
        Mockito.doThrow(new org.springframework.dao.DataIntegrityViolationException("still referenced"))
                .when(doctorService).deleteById(7L);

        mvc.perform(post("/superadmin/doctors/7/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/doctors"))
                .andExpect(flash().attributeExists("error"));
    }
}