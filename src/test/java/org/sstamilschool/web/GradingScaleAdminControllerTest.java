package org.sstamilschool.web;

import java.math.BigDecimal;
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

import org.sstamilschool.controller.GradingScaleAdminController;
import org.sstamilschool.model.SstsGradingScale;
import org.sstamilschool.service.FeatureFlagService;
import org.sstamilschool.service.GradingScaleService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * Mirrors DoctorAdminControllerTest for the /superadmin/grading-scales module.
 * TestSecurityConfig permitAll's every URL, so the real SecurityConfig filter chain
 * is not exercised here -- @PreAuthorize on the controller still denies anonymous
 * and non-super-admin users.
 */
@WebMvcTest(GradingScaleAdminController.class)
@Import(TestSecurityConfig.class)
class GradingScaleAdminControllerTest {

    @Autowired MockMvc mvc;

    @MockitoBean FeatureFlagService featureFlagService;

    @MockitoBean GradingScaleService gradingScaleService;

    @BeforeEach
    void setup() {
        FeatureFlagTestSupport.allReleased(featureFlagService);

        SstsGradingScale scale = new SstsGradingScale();
        scale.setId(1L);
        scale.setName("Standard 100-point");
        scale.setMinA(new BigDecimal("90.00"));
        scale.setMinB(new BigDecimal("80.00"));
        scale.setMinC(new BigDecimal("70.00"));
        scale.setMinD(new BigDecimal("60.00"));
        scale.setIsWeighted(false);
        scale.setIsDefault(true);
        scale.setIsActive(true);

        Mockito.when(gradingScaleService.findAll()).thenReturn(List.of(scale));
        Mockito.when(gradingScaleService.findById(1L)).thenReturn(Optional.of(scale));
        Mockito.when(gradingScaleService.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test void listRequiresAuthentication() throws Exception {
        mvc.perform(get("/superadmin/grading-scales"))
                .andExpect(status().isForbidden());
    }

    @Test void nonSuperAdminGetsForbidden() throws Exception {
        mvc.perform(get("/superadmin/grading-scales").with(user("parent1").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test void listRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/grading-scales").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/grading-scales/list"))
                .andExpect(content().string(containsString("Standard 100-point")))
                .andExpect(content().string(containsString("90.00")))
                .andExpect(content().string(containsString("80.00")))
                .andExpect(content().string(containsString("+ New grading scale")))
                .andExpect(content().string(containsString("/js/inline-delete.js")));
    }

    @Test void listRendersTheEmptyState() throws Exception {
        Mockito.when(gradingScaleService.findAll()).thenReturn(List.of());

        mvc.perform(get("/superadmin/grading-scales").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No grading scales yet. Create the first one.")));
    }

    @Test void newFormRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/grading-scales/new").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/grading-scales/form"))
                .andExpect(content().string(containsString("New grading scale")))
                .andExpect(content().string(containsString("Minimum A")))
                .andExpect(content().string(containsString("step=\"0.01\"")));
    }

    @Test void editFormRendersTheStoredRow() throws Exception {
        mvc.perform(get("/superadmin/grading-scales/1/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/grading-scales/form"))
                .andExpect(content().string(containsString("Edit grading scale")))
                .andExpect(content().string(containsString("Standard 100-point")))
                .andExpect(content().string(containsString("Save changes")));
    }

    @Test void editOfAnUnknownIdRedirectsToTheList() throws Exception {
        Mockito.when(gradingScaleService.findById(404L)).thenReturn(Optional.empty());

        mvc.perform(get("/superadmin/grading-scales/404/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/grading-scales"));
    }

    @Test void createWithValidDataRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/grading-scales")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Honors scale")
                        .param("minA", "93.00")
                        .param("minB", "85.00")
                        .param("minC", "77.00")
                        .param("minD", "70.00")
                        .param("isWeighted", "true")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/grading-scales"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash().attribute("message", "Grading scale created."));

        var captor = ArgumentCaptor.forClass(SstsGradingScale.class);
        Mockito.verify(gradingScaleService).save(captor.capture());
        assertThat(captor.getValue().getName()).isEqualTo("Honors scale");
        assertThat(captor.getValue().isIsWeighted()).isTrue();
        assertThat(captor.getValue().isIsActive()).isTrue();
        assertThat(captor.getValue().getMinA()).isEqualTo(new BigDecimal("93.00"));
    }

    @Test void createWithBlankNameRedirectsWithError() throws Exception {
        mvc.perform(post("/superadmin/grading-scales")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("minA", "90")
                        .param("minB", "80")
                        .param("minC", "70")
                        .param("minD", "60"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/grading-scales/new"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash().attribute("error", "Name is required."));

        Mockito.verify(gradingScaleService, Mockito.never()).save(any());
    }

    @Test void createWithBlankMinARedirectsWithError() throws Exception {
        mvc.perform(post("/superadmin/grading-scales")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Test scale")
                        .param("minB", "80")
                        .param("minC", "70")
                        .param("minD", "60"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/grading-scales/new"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash().attribute("error", "Minimum A is required."));

        Mockito.verify(gradingScaleService, Mockito.never()).save(any());
    }

    @Test void createRefusesOverlongName() throws Exception {
        mvc.perform(post("/superadmin/grading-scales")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "x".repeat(101))
                        .param("minA", "90")
                        .param("minB", "80")
                        .param("minC", "70")
                        .param("minD", "60"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/grading-scales/new"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash().attribute("error", "Name must be 100 characters or fewer."));

        Mockito.verify(gradingScaleService, Mockito.never()).save(any());
    }

    @Test void createSurfacesAConstraintViolationAsAFlashError() throws Exception {
        Mockito.when(gradingScaleService.save(any()))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("CHECK violation"));

        mvc.perform(post("/superadmin/grading-scales")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Test scale")
                        .param("minA", "90")
                        .param("minB", "80")
                        .param("minC", "70")
                        .param("minD", "60"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/grading-scales/new"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash().attributeExists("error"));
    }

    @Test void updateCopiesOntoTheStoredRow() throws Exception {
        mvc.perform(post("/superadmin/grading-scales/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Updated scale")
                        .param("minA", "92.00")
                        .param("minB", "84.00")
                        .param("minC", "76.00")
                        .param("minD", "69.00")
                        .param("isWeighted", "true")
                        .param("isDefault", "false")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/grading-scales"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash().attribute("message", "Grading scale updated."));

        var captor = ArgumentCaptor.forClass(SstsGradingScale.class);
        Mockito.verify(gradingScaleService).save(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(1L);
        assertThat(captor.getValue().getName()).isEqualTo("Updated scale");
        assertThat(captor.getValue().getMinA()).isEqualTo(new BigDecimal("92.00"));
        assertThat(captor.getValue().isIsDefault()).isFalse();
    }

    @Test void updateCanTurnFlagsOff() throws Exception {
        mvc.perform(post("/superadmin/grading-scales/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Updated scale")
                        .param("minA", "92.00")
                        .param("minB", "84.00")
                        .param("minC", "76.00")
                        .param("minD", "69.00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/grading-scales"));

        var captor = ArgumentCaptor.forClass(SstsGradingScale.class);
        Mockito.verify(gradingScaleService).save(captor.capture());
        assertThat(captor.getValue().isIsWeighted()).isFalse();
        assertThat(captor.getValue().isIsDefault()).isFalse();
        assertThat(captor.getValue().isIsActive()).isFalse();
    }

    @Test void updateRejectsAClientSuppliedId() throws Exception {
        mvc.perform(post("/superadmin/grading-scales/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("id", "999")
                        .param("name", "Updated scale")
                        .param("minA", "92.00")
                        .param("minB", "84.00")
                        .param("minC", "76.00")
                        .param("minD", "69.00")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/grading-scales"));

        var captor = ArgumentCaptor.forClass(SstsGradingScale.class);
        Mockito.verify(gradingScaleService).save(captor.capture());
        assertThat(captor.getValue().getId()).as("id must come from the path, not the body")
                .isEqualTo(1L);
    }

    @Test void updateOfAnUnknownIdRedirectsToTheList() throws Exception {
        Mockito.when(gradingScaleService.findById(404L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/grading-scales/404")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Ghost scale")
                        .param("minA", "90")
                        .param("minB", "80")
                        .param("minC", "70")
                        .param("minD", "60"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/grading-scales"));

        Mockito.verify(gradingScaleService, Mockito.never()).save(any());
    }

    @Test void updateWithBlankMinDReturnsToTheFormWithAnError() throws Exception {
        mvc.perform(post("/superadmin/grading-scales/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Updated scale")
                        .param("minA", "92.00")
                        .param("minB", "84.00")
                        .param("minC", "76.00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/grading-scales/1/edit"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash().attribute("error", "Minimum D is required."));

        Mockito.verify(gradingScaleService, Mockito.never()).save(any());
    }

    @Test void deleteRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/grading-scales/1/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/grading-scales"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash().attribute("message", "Grading scale deleted."));

        Mockito.verify(gradingScaleService).deleteById(eq(1L));
    }

    @Test void deleteOfAnUnknownIdReportsNotFoundAndDeletesNothing() throws Exception {
        Mockito.when(gradingScaleService.findById(404L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/grading-scales/404/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/grading-scales"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash().attribute("error", "Grading scale not found."));

        Mockito.verify(gradingScaleService, Mockito.never()).deleteById(any());
    }

    @Test void deleteSurfacesAConstraintViolationAsAFlashError() throws Exception {
        Mockito.doThrow(new org.springframework.dao.DataIntegrityViolationException("still referenced"))
                .when(gradingScaleService).deleteById(1L);

        mvc.perform(post("/superadmin/grading-scales/1/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/grading-scales"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash().attributeExists("error"));
    }
}
