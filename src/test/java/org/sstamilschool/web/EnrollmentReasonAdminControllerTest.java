package org.sstamilschool.web;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import org.sstamilschool.controller.EnrollmentReasonAdminController;
import org.sstamilschool.model.SstsEnrollmentReason;
import org.sstamilschool.service.EnrollmentReasonService;
import org.sstamilschool.service.FeatureFlagService;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(EnrollmentReasonAdminController.class)
@Import(TestSecurityConfig.class)
class EnrollmentReasonAdminControllerTest {

    @BeforeEach
    void stubEveryModuleAsReleased() {
        FeatureFlagTestSupport.allReleased(featureFlagService);
    }

    @Autowired MockMvc mvc;

    @MockitoBean FeatureFlagService featureFlagService;

    @MockitoBean EnrollmentReasonService enrollmentReasonService;

    @BeforeEach
    void setup() {
        SstsEnrollmentReason reason = new SstsEnrollmentReason();
        reason.setId(1L);
        reason.setCode("new_enrollment");
        reason.setLabel("New Enrollment");
        reason.setIsActive(true);

        Mockito.when(enrollmentReasonService.findAll()).thenReturn(List.of(reason));
        Mockito.when(enrollmentReasonService.findById(1L)).thenReturn(java.util.Optional.of(reason));
    }

    @Test void listRequiresAuthentication() throws Exception {
        mvc.perform(get("/superadmin/enrollment-reasons"))
                .andExpect(status().isForbidden());
    }

    @Test void nonSuperAdminGetsForbidden() throws Exception {
        mvc.perform(get("/superadmin/enrollment-reasons").with(user("parent1").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test void listRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/enrollment-reasons").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/enrollment-reasons/list"))
                .andExpect(content().string(containsString("new_enrollment")))
                .andExpect(content().string(containsString("New Enrollment")))
                .andExpect(content().string(containsString("/js/inline-delete.js")));
    }

    @Test void newFormRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/enrollment-reasons/new").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/enrollment-reasons/form"))
                .andExpect(content().string(containsString("New enrollment reason")))
                .andExpect(content().string(containsString("Code")));
    }

    @Test void createWithValidDataRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/enrollment-reasons")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "transfer_in")
                        .param("label", "Transfer In")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/enrollment-reasons"));
        Mockito.verify(enrollmentReasonService).save(any());
    }

    @Test void createWithMissingCodeRedirectsWithError() throws Exception {
        mvc.perform(post("/superadmin/enrollment-reasons")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("label", "Transfer In"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/enrollment-reasons/new"));
        Mockito.verify(enrollmentReasonService, Mockito.never()).save(any());
    }

    @Test void updateRedirectsToList() throws Exception {
        SstsEnrollmentReason existing = new SstsEnrollmentReason();
        existing.setId(1L);
        existing.setCode("new_enrollment");
        existing.setLabel("New Enrollment");
        existing.setIsActive(true);
        Mockito.when(enrollmentReasonService.findById(1L)).thenReturn(java.util.Optional.of(existing));

        mvc.perform(post("/superadmin/enrollment-reasons/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "transfer_out")
                        .param("label", "Transfer Out")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/enrollment-reasons"));
    }

    @Test void deleteRedirectsToList() throws Exception {
        Mockito.when(enrollmentReasonService.deleteById(1L)).thenReturn(true);
        mvc.perform(post("/superadmin/enrollment-reasons/1/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/enrollment-reasons"));
    }

    @Test void deleteOfMissingReasonRedirectsWithError() throws Exception {
        Mockito.when(enrollmentReasonService.deleteById(99L)).thenReturn(false);
        mvc.perform(post("/superadmin/enrollment-reasons/99/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/enrollment-reasons"));
    }
}
