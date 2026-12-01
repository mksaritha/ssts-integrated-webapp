package org.sstamilschool.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import org.sstamilschool.controller.TestScoreAdminController;
import org.sstamilschool.model.SstsRole;
import org.sstamilschool.model.SstsStudent;
import org.sstamilschool.model.SstsTestScore;
import org.sstamilschool.model.SstsTestType;
import org.sstamilschool.model.SstsUser;
import org.sstamilschool.service.FeatureFlagService;
import org.sstamilschool.service.StudentService;
import org.sstamilschool.service.TestScoreService;
import org.sstamilschool.service.TestTypeService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * @WebMvcTest slice for the test-scores module.
 *
 * <p>The POST tests authenticate as a real {@code SstsUser} rather than a plain
 * Spring Security user, because ssts_test_scores.recorded_by is NOT NULL and is
 * stamped from the principal -- a slice test whose principal is not an
 * SstsUser would exercise a path the app cannot actually reach.
 */
@WebMvcTest(TestScoreAdminController.class)
@Import(TestSecurityConfig.class)
class TestScoreAdminControllerTest {

    @Autowired MockMvc mvc;

    @MockitoBean TestScoreService testScoreService;
    @MockitoBean StudentService studentService;
    @MockitoBean TestTypeService testTypeService;
    /** Loaded because CommonModelAdvice (a @ControllerAdvice) is in every slice. */
    @MockitoBean FeatureFlagService featureFlagService;

    @BeforeEach
    void stubEveryModuleAsReleased() {
        FeatureFlagTestSupport.allReleased(featureFlagService);
    }

    // ------------------------------------------------------------- fixtures

    private static SstsUser admin(String username) {
        SstsRole role = new SstsRole();
        role.setName("super_admin");
        SstsUser u = new SstsUser();
        u.setId(1L);
        u.setUsername(username);
        u.setFullName("Test Admin");
        u.setUserType("admin");
        u.setRole(role);
        return u;
    }

    /**
     * The acting super-admin, as an SstsUser principal. Authorities come from
     * SstsUser.getAuthorities(), so the role name is what grants access.
     *
     * <p>{@code authentication(...)} rather than {@code user(...)} on purpose:
     * SecurityMockMvcRequestPostProcessors.user(UserDetails) resolves the
     * principal to the username STRING, so the controller would not see an
     * SstsUser and could not stamp recorded_by. In the running app the principal
     * IS the entity (SstsUserDetailsService returns it), so the token below is
     * the faithful shape.
     */
    private static RequestPostProcessor asSuperAdmin() {
        SstsUser admin = admin("ssts_admin");
        return authentication(new UsernamePasswordAuthenticationToken(admin, "n/a", admin.getAuthorities()));
    }

    private static SstsStudent student(long id, String first, String last) {
        SstsStudent s = new SstsStudent();
        s.setId(id);
        s.setFirstName(first);
        s.setLastName(last);
        return s;
    }

    private static SstsTestType testType(long id, String name) {
        SstsTestType t = new SstsTestType();
        t.setId(id);
        t.setName(name);
        return t;
    }

    private static SstsTestScore row(long id, String earned, String max, String uploaded) {
        SstsTestScore s = new SstsTestScore();
        s.setId(id);
        s.setStudent(student(4L, "Kavya", "Raman"));
        s.setTestType(testType(2L, "Unit 2"));
        s.setTestDate(LocalDate.parse("2026-02-13"));
        s.setScore(new BigDecimal(earned));
        s.setMaxScore(new BigDecimal(max));
        s.setUploadedFile(uploaded);
        s.setRecordedBy(admin("ssts_admin"));
        return s;
    }

    @BeforeEach
    void stubThePickers() {
        when(studentService.findAll()).thenReturn(List.of(
                student(4L, "Kavya", "Raman"),
                student(5L, "Arun", "Sundaram")));
        when(testTypeService.findAll()).thenReturn(List.of(
                testType(2L, "Unit 2"),
                testType(3L, "Final")));
    }

    // ---------------------------------------------------------------- list

    @Test
    void listRendersEveryScoreRow() throws Exception {
        when(testScoreService.findAll()).thenReturn(List.of(
                row(1L, "45.00", "50.00", "unit2.pdf"),
                row(2L, "88.50", "100.00", null)));

        mvc.perform(get("/superadmin/test-scores").with(asSuperAdmin()))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/test-scores/list"))
                .andExpect(content().string(containsString("Kavya Raman")))
                .andExpect(content().string(containsString("Unit 2")))
                .andExpect(content().string(containsString("45.00")))
                .andExpect(content().string(containsString("88.50")))
                .andExpect(content().string(containsString("unit2.pdf")));
    }

    @Test
    void listShowsAnEmptyStateRatherThanAnEmptyTable() throws Exception {
        when(testScoreService.findAll()).thenReturn(List.of());

        mvc.perform(get("/superadmin/test-scores").with(asSuperAdmin()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No test scores yet")));
    }

    // ---------------------------------------------------------------- form

    @Test
    void newFormOffersBothPickers() throws Exception {
        mvc.perform(get("/superadmin/test-scores/new").with(asSuperAdmin()))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/test-scores/form"))
                .andExpect(content().string(containsString("New test score")))
                .andExpect(content().string(containsString("Kavya Raman")))
                .andExpect(content().string(containsString("Arun Sundaram")))
                .andExpect(content().string(containsString("Unit 2")))
                .andExpect(content().string(containsString("Final")));
    }

    @Test
    void editingAnExistingScorePreselectsItsStudentAndTestType() throws Exception {
        when(testScoreService.findById(1L)).thenReturn(Optional.of(row(1L, "45.00", "50.00", "unit2.pdf")));

        mvc.perform(get("/superadmin/test-scores/1/edit").with(asSuperAdmin()))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/test-scores/form"))
                .andExpect(content().string(containsString("Edit test score")))
                .andExpect(content().string(containsString("unit2.pdf")));

        // The stored student/test type are the SELECTED option, not just one of
        // the offered ones. AssertJ rather than a hamcrest matcher because the
        // attributes are written one per line and Thymeleaf keeps them there.
        String html = mvc.perform(get("/superadmin/test-scores/1/edit").with(asSuperAdmin()))
                .andReturn().getResponse().getContentAsString();

        assertThat(html)
                .containsPattern("(?s)<option\\s+value=\"4\"\\s+selected=\"selected\"\\s*>\\s*Kavya Raman")
                .containsPattern("(?s)<option\\s+value=\"2\"\\s+selected=\"selected\"\\s*>\\s*Unit 2");
    }

    @Test
    void editingAMissingScoreRedirectsToTheList() throws Exception {
        when(testScoreService.findById(404L)).thenReturn(Optional.empty());

        mvc.perform(get("/superadmin/test-scores/404/edit").with(asSuperAdmin()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/test-scores"));
    }

    /**
     * Same guard the donations form carries: button--ghost has no CSS rule
     * anywhere in the project, so it renders as a second primary button beside
     * Save. An undefined class renders silently, so only markup catches it.
     */
    @Test
    void cancelLinkUsesTheSameSecondaryClassAsEveryOtherAdminForm() throws Exception {
        String html = mvc.perform(get("/superadmin/test-scores/new").with(asSuperAdmin()))
                .andReturn().getResponse().getContentAsString();

        assertThat(html)
                .contains("class=\"button secondary\"")
                .doesNotContain("button--ghost");
    }

    // -------------------------------------------------------------- create

    @Test
    void createStampsTheSignedInSuperAdminAsTheRecorder() throws Exception {
        mvc.perform(post("/superadmin/test-scores").with(asSuperAdmin()).with(csrf())
                        .param("student.id", "4")
                        .param("testType.id", "2")
                        .param("testDate", "2026-02-13")
                        .param("score", "45.00")
                        .param("maxScore", "50.00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/test-scores"))
                .andExpect(flash().attribute("message", "Test score created."));

        ArgumentCaptor<SstsTestScore> captor = ArgumentCaptor.forClass(SstsTestScore.class);
        verify(testScoreService).save(captor.capture());

        SstsTestScore saved = captor.getValue();
        assertThat(saved.getStudent().getId()).isEqualTo(4L);
        assertThat(saved.getTestType().getId()).isEqualTo(2L);
        assertThat(saved.getTestDate()).isEqualTo(LocalDate.parse("2026-02-13"));
        assertThat(saved.getScore()).isEqualByComparingTo(new BigDecimal("45.00"));
        assertThat(saved.getMaxScore()).isEqualByComparingTo(new BigDecimal("50.00"));
        assertThat(saved.getRecordedBy().getUsername()).isEqualTo("ssts_admin");
    }

    /** A blank maximum falls back to the entity's own 100.00 default. */
    @Test
    void aBlankMaximumIsStoredAsOneHundred() throws Exception {
        mvc.perform(post("/superadmin/test-scores").with(asSuperAdmin()).with(csrf())
                        .param("student.id", "4")
                        .param("testType.id", "2")
                        .param("testDate", "2026-02-13")
                        .param("score", "45.00")
                        .param("maxScore", ""))
                .andExpect(status().is3xxRedirection());

        ArgumentCaptor<SstsTestScore> captor = ArgumentCaptor.forClass(SstsTestScore.class);
        verify(testScoreService).save(captor.capture());
        assertThat(captor.getValue().getMaxScore()).isEqualByComparingTo(new BigDecimal("100.00"));
    }

    /**
     * recorded_by is NOT NULL and answers "who entered this score", so it must
     * not be client-settable: the binder denies it and the controller stamps the
     * principal instead. A posted recordedBy.username must be ignored entirely.
     */
    @Test
    void aPostedRecorderIsIgnoredInFavourOfTheSignedInAdmin() throws Exception {
        mvc.perform(post("/superadmin/test-scores").with(asSuperAdmin()).with(csrf())
                        .param("student.id", "4")
                        .param("testType.id", "2")
                        .param("testDate", "2026-02-13")
                        .param("score", "45.00")
                        .param("recordedBy.username", "someone_else")
                        .param("recordedBy.id", "99"))
                .andExpect(status().is3xxRedirection());

        ArgumentCaptor<SstsTestScore> captor = ArgumentCaptor.forClass(SstsTestScore.class);
        verify(testScoreService).save(captor.capture());
        assertThat(captor.getValue().getRecordedBy().getUsername()).isEqualTo("ssts_admin");
    }

    @Test
    void aMissingStudentBecomesAFlashNotA500() throws Exception {
        mvc.perform(post("/superadmin/test-scores").with(asSuperAdmin()).with(csrf())
                        .param("testType.id", "2")
                        .param("testDate", "2026-02-13")
                        .param("score", "45.00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/test-scores/new"))
                .andExpect(flash().attribute("error", "Choose a student."));

        verify(testScoreService, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void aScoreAboveTheMaximumBecomesAFlashNotA500() throws Exception {
        mvc.perform(post("/superadmin/test-scores").with(asSuperAdmin()).with(csrf())
                        .param("student.id", "4")
                        .param("testType.id", "2")
                        .param("testDate", "2026-02-13")
                        .param("score", "60.00")
                        .param("maxScore", "50.00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("error", "The score cannot be greater than the maximum score."));

        verify(testScoreService, org.mockito.Mockito.never()).save(any());
    }

    /** The join columns and decimal widths are the database's job; surface them readably. */
    @Test
    void aConstraintViolationBecomesAFlashNotA500() throws Exception {
        doThrow(new DataIntegrityViolationException("chk violation"))
                .when(testScoreService).save(any(SstsTestScore.class));

        mvc.perform(post("/superadmin/test-scores").with(asSuperAdmin()).with(csrf())
                        .param("student.id", "4")
                        .param("testType.id", "2")
                        .param("testDate", "2026-02-13")
                        .param("score", "45.00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/test-scores/new"))
                .andExpect(flash().attributeExists("error"));
    }

    // -------------------------------------------------------------- update

    @Test
    void updateSavesOntoTheStoredRowAndRedirects() throws Exception {
        when(testScoreService.findById(1L)).thenReturn(Optional.of(row(1L, "45.00", "50.00", "unit2.pdf")));

        mvc.perform(post("/superadmin/test-scores/1").with(asSuperAdmin()).with(csrf())
                        .param("student.id", "4")
                        .param("testType.id", "2")
                        .param("testDate", "2026-03-02")
                        .param("score", "47.25")
                        .param("maxScore", "50.00")
                        .param("notes", "Improved on the essay"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/test-scores"))
                .andExpect(flash().attribute("message", "Test score updated."));

        ArgumentCaptor<SstsTestScore> captor = ArgumentCaptor.forClass(SstsTestScore.class);
        verify(testScoreService).save(captor.capture());

        SstsTestScore saved = captor.getValue();
        assertThat(saved.getId()).isEqualTo(1L);
        assertThat(saved.getScore()).isEqualByComparingTo(new BigDecimal("47.25"));
        assertThat(saved.getTestDate()).isEqualTo(LocalDate.parse("2026-03-02"));
        assertThat(saved.getNotes()).isEqualTo("Improved on the essay");
    }

    /**
     * The load-bearing update rule: an edit by one admin must not make them
     * look like the person who took the score, so recordedBy comes from the
     * stored row and the posted value is ignored.
     */
    @Test
    void updatePreservesTheOriginalRecorder() throws Exception {
        SstsTestScore stored = row(1L, "45.00", "50.00", "unit2.pdf");
        SstsUser original = admin("original_teacher");
        original.setId(7L);
        original.setUsername("original_teacher");
        SstsRole teacher = new SstsRole();
        teacher.setName("teacher");
        original.setRole(teacher);
        stored.setRecordedBy(original);
        when(testScoreService.findById(1L)).thenReturn(Optional.of(stored));

        mvc.perform(post("/superadmin/test-scores/1").with(asSuperAdmin()).with(csrf())
                        .param("student.id", "4")
                        .param("testType.id", "2")
                        .param("testDate", "2026-03-02")
                        .param("score", "47.25")
                        .param("recordedBy.username", "ssts_admin"))
                .andExpect(status().is3xxRedirection());

        ArgumentCaptor<SstsTestScore> captor = ArgumentCaptor.forClass(SstsTestScore.class);
        verify(testScoreService).save(captor.capture());
        assertThat(captor.getValue().getRecordedBy().getUsername()).isEqualTo("original_teacher");
    }

    @Test
    void updatingAMissingScoreReportsAnErrorAndSavesNothing() throws Exception {
        when(testScoreService.findById(404L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/test-scores/404").with(asSuperAdmin()).with(csrf())
                        .param("student.id", "4")
                        .param("testType.id", "2")
                        .param("testDate", "2026-03-02")
                        .param("score", "47.25"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/test-scores"))
                .andExpect(flash().attribute("error", "That test score no longer exists."));

        verify(testScoreService, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void anInvalidUpdateReturnsToTheEditForm() throws Exception {
        when(testScoreService.findById(1L)).thenReturn(Optional.of(row(1L, "45.00", "50.00", "unit2.pdf")));

        mvc.perform(post("/superadmin/test-scores/1").with(asSuperAdmin()).with(csrf())
                        .param("student.id", "4")
                        .param("testType.id", "2")
                        .param("testDate", "2026-03-02")
                        .param("score", "-1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/test-scores/1/edit"))
                .andExpect(flash().attribute("error", "A score cannot be negative."));

        verify(testScoreService, org.mockito.Mockito.never()).save(any());
    }

    // -------------------------------------------------------------- delete

    @Test
    void deleteRemovesTheRow() throws Exception {
        when(testScoreService.findById(1L)).thenReturn(Optional.of(row(1L, "45.00", "50.00", "unit2.pdf")));

        mvc.perform(post("/superadmin/test-scores/1/delete").with(asSuperAdmin()).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/test-scores"))
                .andExpect(flash().attribute("message", "Test score deleted."));

        verify(testScoreService).deleteById(1L);
    }

    @Test
    void deletingAMissingRowReportsAnErrorAndDeletesNothing() throws Exception {
        when(testScoreService.findById(404L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/test-scores/404/delete").with(asSuperAdmin()).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("error", "That test score no longer exists."));

        verify(testScoreService, org.mockito.Mockito.never()).deleteById(any());
    }

    // -------------------------------------------------------- the form model

    @Test
    void theNewFormModelCarriesBothPickerLists() throws Exception {
        mvc.perform(get("/superadmin/test-scores/new").with(asSuperAdmin()))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("students", "testTypes", "score"));
    }

    // -------------------------------------------------------- authorization

    /**
     * @PreAuthorize on the controller is defense in depth -- the URL chain
     * already covers /superadmin/** -- so a plain admin is refused here too.
     */
    @Test
    void aPlainAdminIsRefusedTheTestScoresModule() throws Exception {
        mvc.perform(get("/superadmin/test-scores").with(user("plain").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void aPlainAdminCannotPostIntoTheModule() throws Exception {
        mvc.perform(post("/superadmin/test-scores").with(user("plain").roles("ADMIN")).with(csrf())
                        .param("student.id", "4")
                        .param("testType.id", "2")
                        .param("testDate", "2026-02-13")
                        .param("score", "45.00"))
                .andExpect(status().isForbidden());

        verify(testScoreService, org.mockito.Mockito.never()).save(any(SstsTestScore.class));
    }
}