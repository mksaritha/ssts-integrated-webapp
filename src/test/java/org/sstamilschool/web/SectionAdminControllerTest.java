package org.sstamilschool.web;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import org.sstamilschool.controller.SectionAdminController;
import org.sstamilschool.model.SstsCourse;
import org.sstamilschool.model.SstsSection;
import org.sstamilschool.model.SstsUser;
import org.sstamilschool.repository.SstsUserRepository;
import org.sstamilschool.service.CourseService;
import org.sstamilschool.service.FeatureFlagService;
import org.sstamilschool.service.SectionService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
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
 * Mirrors RoleAdminControllerTest / CalendarAdminControllerTest for the
 * /superadmin/sections module. TestSecurityConfig permitAll's every URL, so the
 * real SecurityConfig filter chain is not exercised here -- @PreAuthorize on the
 * controller still denies anonymous and non-super-admin users (the saved-request
 * redirect lives in the real filter chain, verified elsewhere).
 *
 * <p>The two reference pickers post plain ids rather than bound entities, so the
 * tests assert on the RESOLVED reference reaching save(), not on the posted
 * object -- which is the property that makes a crafted POST harmless.
 */
@WebMvcTest(SectionAdminController.class)
@Import(TestSecurityConfig.class)
class SectionAdminControllerTest {

    @Autowired MockMvc mvc;

    // Loaded because CommonModelAdvice (a @ControllerAdvice) is in every slice.
    @MockitoBean FeatureFlagService featureFlagService;
    @MockitoBean SectionService sectionService;
    @MockitoBean CourseService courseService;
    @MockitoBean SstsUserRepository userRepository;

    private SstsCourse course;
    private SstsUser staffTeacher;
    private SstsUser parentUser;

    @BeforeEach
    void stubEveryModuleAsReleased() {
        FeatureFlagTestSupport.allReleased(featureFlagService);
    }

    @BeforeEach
    void setup() {
        course = new SstsCourse();
        course.setId(1L);
        course.setCode("TAM101");
        course.setName("Tamil I");

        staffTeacher = new SstsUser();
        staffTeacher.setId(5L);
        staffTeacher.setUserType("staff");
        staffTeacher.setFullName("Ravi Kumar");

        parentUser = new SstsUser();
        parentUser.setId(6L);
        parentUser.setUserType("parent");
        parentUser.setFullName("Geetha Raman");

        SstsSection section = section(1L, staffTeacher);
        Mockito.when(sectionService.findAll()).thenReturn(List.of(section));
        Mockito.when(sectionService.findById(1L)).thenReturn(Optional.of(section));
        Mockito.when(sectionService.findById(99L)).thenReturn(Optional.empty());
        Mockito.when(courseService.findAll()).thenReturn(List.of(course));
        Mockito.when(courseService.findById(1L)).thenReturn(Optional.of(course));
        // Only STAFF_USER_TYPE is ever queried, so this single stub is the whole
        // teacher dropdown; a parent is never returned by it.
        Mockito.when(userRepository.findByUserType("staff")).thenReturn(List.of(staffTeacher));
        Mockito.when(userRepository.findById(5L)).thenReturn(Optional.of(staffTeacher));
        Mockito.when(userRepository.findById(6L)).thenReturn(Optional.of(parentUser));
        Mockito.when(sectionService.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test void listRequiresAuthentication() throws Exception {
        mvc.perform(get("/superadmin/sections"))
                .andExpect(status().isForbidden());
    }

    @Test void nonSuperAdminGetsForbidden() throws Exception {
        mvc.perform(get("/superadmin/sections").with(user("parent1").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test void listRendersForSuperAdmin() throws Exception {
        // @WebMvcTest renders the real Thymeleaf template, so the content
        // assertions prove the LAZY course/teacher references and the shared
        // delete-confirm script actually reached the response.
        mvc.perform(get("/superadmin/sections").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/sections/list"))
                .andExpect(content().string(containsString("Tamil I")))
                .andExpect(content().string(containsString("Ravi Kumar")))
                .andExpect(content().string(containsString("B-12")))
                .andExpect(content().string(containsString("2026-2027")))
                .andExpect(content().string(containsString("+ New section")))
                .andExpect(content().string(containsString("/js/inline-delete.js")));
    }

    @Test void newFormRendersBothDropdownOptions() throws Exception {
        mvc.perform(get("/superadmin/sections/new").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/sections/form"))
                .andExpect(content().string(containsString("New section")))
                .andExpect(content().string(containsString("TAM101")))
                .andExpect(content().string(containsString("Ravi Kumar")));
    }

    @Test void editFormSelectsTheCurrentCourseAndTeacher() throws Exception {
        String html = mvc.perform(get("/superadmin/sections/1/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/sections/form"))
                .andExpect(content().string(containsString("Edit section")))
                .andReturn().getResponse().getContentAsString();

        // Attribute order inside <option> is Thymeleaf's, not ours, so the
        // assertion is scoped to the single tag rather than a fixed substring.
        assertThat(optionTagFor(html, "1"))
                .as("the section's current course must be the selected option")
                .contains("selected=\"selected\"");
        assertThat(optionTagFor(html, "5"))
                .as("the section's current teacher must be the selected option")
                .contains("selected=\"selected\"");
    }

    @Test void editOfAnUnknownIdRedirectsToTheList() throws Exception {
        mvc.perform(get("/superadmin/sections/99/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/sections"));
    }

    @Test void createWithValidDataResolvesReferencesAndRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/sections")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("courseId", "1")
                        .param("teacherId", "5")
                        .param("room", "B-12")
                        .param("period", "1")
                        .param("capacity", "20")
                        .param("academicYear", "2026-2027")
                        .param("term", "Fall"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/sections"))
                .andExpect(flash().attribute("message", "Section created."));

        var captor = ArgumentCaptor.forClass(SstsSection.class);
        Mockito.verify(sectionService).save(captor.capture());
        SstsSection saved = captor.getValue();
        assertThat(saved.getCourse())
                .as("the posted id must be resolved through the service, never bound")
                .isSameAs(course);
        assertThat(saved.getTeacher()).isSameAs(staffTeacher);
        assertThat(saved.getRoom()).isEqualTo("B-12");
        assertThat(saved.getPeriod()).isEqualTo(1);
        assertThat(saved.getCapacity()).isEqualTo(20);
        assertThat(saved.getAcademicYear()).isEqualTo("2026-2027");
        assertThat(saved.getTerm()).isEqualTo("Fall");
    }

    @Test void createWithoutACourseNeverReachesTheService() throws Exception {
        mvc.perform(post("/superadmin/sections")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("teacherId", "5")
                        .param("room", "B-12")
                        .param("period", "1")
                        .param("capacity", "20")
                        .param("academicYear", "2026-2027")
                        .param("term", "Fall"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/sections/new"))
                .andExpect(flash().attributeExists("error"));

        Mockito.verify(sectionService, never()).save(any());
    }

    @Test void createRejectsAMalformedAcademicYear() throws Exception {
        // The form's pattern is client-side only, so the controller re-checks it.
        mvc.perform(post("/superadmin/sections")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("courseId", "1")
                        .param("teacherId", "5")
                        .param("room", "B-12")
                        .param("period", "1")
                        .param("capacity", "20")
                        .param("academicYear", "20262027")
                        .param("term", "Fall"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/sections/new"))
                .andExpect(flash().attributeExists("error"));

        Mockito.verify(sectionService, never()).save(any());
    }

    @Test void createRejectsAnOversizedRoomEvenThoughTheFormCapsIt() throws Exception {
        mvc.perform(post("/superadmin/sections")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("courseId", "1")
                        .param("teacherId", "5")
                        .param("room", "R".repeat(51))
                        .param("period", "1")
                        .param("capacity", "20")
                        .param("academicYear", "2026-2027")
                        .param("term", "Fall"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/sections/new"))
                .andExpect(flash().attributeExists("error"));

        Mockito.verify(sectionService, never()).save(any());
    }

    @Test void createRejectsANonStaffTeacher() throws Exception {
        // ssts_sections.teacher_id is a plain FK to ssts_users(id) and cannot
        // check user_type, so the staff rule has to be enforced here.
        mvc.perform(post("/superadmin/sections")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("courseId", "1")
                        .param("teacherId", "6")
                        .param("room", "B-12")
                        .param("period", "1")
                        .param("capacity", "20")
                        .param("academicYear", "2026-2027")
                        .param("term", "Fall"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/sections/new"))
                .andExpect(flash().attributeExists("error"));

        Mockito.verify(sectionService, never()).save(any());
    }

    @Test void createRejectsAnUnknownCourse() throws Exception {
        Mockito.when(courseService.findById(404L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/sections")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("courseId", "404")
                        .param("teacherId", "5")
                        .param("room", "B-12")
                        .param("period", "1")
                        .param("capacity", "20")
                        .param("academicYear", "2026-2027")
                        .param("term", "Fall"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/sections/new"))
                .andExpect(flash().attributeExists("error"));

        Mockito.verify(sectionService, never()).save(any());
    }

    @Test void createTranslatesAConstraintViolationIntoAFlashError() throws Exception {
        Mockito.when(sectionService.save(any()))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("fk violation"));

        mvc.perform(post("/superadmin/sections")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("courseId", "1")
                        .param("teacherId", "5")
                        .param("room", "B-12")
                        .param("period", "1")
                        .param("capacity", "20")
                        .param("academicYear", "2026-2027")
                        .param("term", "Fall"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/sections/new"))
                .andExpect(flash().attributeExists("error"));
    }

    @Test void createStoresAnUntickedActiveBoxAsFalse() throws Exception {
        // An unticked box submits only the hidden companion, so this is the same
        // request the form really makes and it must store false rather than the
        // entity's true default.
        mvc.perform(post("/superadmin/sections")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("courseId", "1")
                        .param("teacherId", "5")
                        .param("room", "B-12")
                        .param("period", "1")
                        .param("capacity", "20")
                        .param("academicYear", "2026-2027")
                        .param("term", "Fall")
                        .param("isActive", "false"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/sections"));

        var captor = ArgumentCaptor.forClass(SstsSection.class);
        Mockito.verify(sectionService).save(captor.capture());
        assertThat(captor.getValue().isIsActive())
                .as("an unticked Active box must store false, not the entity's true default")
                .isFalse();
    }

    @Test void createStoresATickedActiveBoxAsTrue() throws Exception {
        // A ticked box submits true FIRST and the hidden companion second,
        // because Spring's data binder keeps the first submitted value for a
        // scalar property. Submitting them the other way round silently pins
        // every section to false -- this test is what catches that reversal.
        mvc.perform(post("/superadmin/sections")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("courseId", "1")
                        .param("teacherId", "5")
                        .param("room", "B-12")
                        .param("period", "1")
                        .param("capacity", "20")
                        .param("academicYear", "2026-2027")
                        .param("term", "Fall")
                        .param("isActive", "true")
                        .param("isActive", "false"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/sections"));

        var captor = ArgumentCaptor.forClass(SstsSection.class);
        Mockito.verify(sectionService).save(captor.capture());
        assertThat(captor.getValue().isIsActive())
                .as("the checkbox value must win over the hidden companion when ticked")
                .isTrue();
    }

    @Test void updateWritesOntoTheStoredRowAndKeepsItsId() throws Exception {
        mvc.perform(post("/superadmin/sections/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("courseId", "1")
                        .param("teacherId", "5")
                        .param("room", "C-04")
                        .param("period", "2")
                        .param("capacity", "25")
                        .param("academicYear", "2026-2027")
                        .param("term", "Spring"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/sections"))
                .andExpect(flash().attribute("message", "Section updated."));

        var captor = ArgumentCaptor.forClass(SstsSection.class);
        Mockito.verify(sectionService).save(captor.capture());
        SstsSection saved = captor.getValue();
        assertThat(saved.getId())
                .as("the id must come from the path variable, never from the request body")
                .isEqualTo(1L);
        assertThat(saved.getRoom()).isEqualTo("C-04");
        assertThat(saved.getPeriod()).isEqualTo(2);
        assertThat(saved.getTerm()).isEqualTo("Spring");
    }

    @Test void updateRejectsAClientSuppliedId() throws Exception {
        // @InitBinder("section") denies id, and update copies onto the STORED
        // row, so a crafted id param cannot retarget the write onto section 99.
        mvc.perform(post("/superadmin/sections/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("id", "99")
                        .param("courseId", "1")
                        .param("teacherId", "5")
                        .param("room", "C-04")
                        .param("period", "2")
                        .param("capacity", "25")
                        .param("academicYear", "2026-2027")
                        .param("term", "Spring"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/sections"));

        var captor = ArgumentCaptor.forClass(SstsSection.class);
        Mockito.verify(sectionService).save(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(1L);
    }

    @Test void updateOfAnUnknownIdRedirectsToTheList() throws Exception {
        mvc.perform(post("/superadmin/sections/99")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("courseId", "1")
                        .param("teacherId", "5")
                        .param("room", "C-04")
                        .param("period", "2")
                        .param("capacity", "25")
                        .param("academicYear", "2026-2027")
                        .param("term", "Spring"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/sections"))
                .andExpect(flash().attribute("error", "Section not found."));

        Mockito.verify(sectionService, never()).save(any());
    }

    @Test void updateWithAnInvalidFieldRedirectsBackToTheForm() throws Exception {
        mvc.perform(post("/superadmin/sections/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("courseId", "1")
                        .param("teacherId", "5")
                        .param("room", "C-04")
                        .param("period", "0")
                        .param("capacity", "25")
                        .param("academicYear", "2026-2027")
                        .param("term", "Spring"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/sections/1/edit"))
                .andExpect(flash().attributeExists("error"));

        Mockito.verify(sectionService, never()).save(any());
    }

    @Test void deleteRedirectsToTheList() throws Exception {
        mvc.perform(post("/superadmin/sections/1/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/sections"))
                .andExpect(flash().attribute("message", "Section deleted."));

        Mockito.verify(sectionService).deleteById(1L);
    }

    @Test void deleteOfAnUnknownIdReportsNotFoundAndDeletesNothing() throws Exception {
        mvc.perform(post("/superadmin/sections/99/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/sections"))
                .andExpect(flash().attribute("error", "Section not found."));

        Mockito.verify(sectionService, never()).deleteById(any());
    }

    @Test void deleteTranslatesAConstraintViolationIntoAFlashError() throws Exception {
        Mockito.doThrow(new org.springframework.dao.DataIntegrityViolationException("fk violation"))
                .when(sectionService).deleteById(1L);

        mvc.perform(post("/superadmin/sections/1/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/sections"))
                .andExpect(flash().attributeExists("error"));
    }

    private SstsSection section(Long id, SstsUser teacher) {
        SstsSection section = new SstsSection();
        section.setId(id);
        section.setCourse(course);
        section.setTeacher(teacher);
        section.setRoom("B-12");
        section.setPeriod(1);
        section.setCapacity(20);
        section.setAcademicYear("2026-2027");
        section.setTerm("Fall");
        section.setIsActive(true);
        return section;
    }

    /**
     * The single {@code <option>} tag carrying {@code value="<value>"}, so an
     * assertion about its attributes does not depend on the order Thymeleaf
     * happens to write {@code th:value} and {@code th:selected} in.
     */
    private static String optionTagFor(String html, String value) {
        var matcher = Pattern.compile("<option[^>]*value=\"" + Pattern.quote(value) + "\"[^>]*>")
                .matcher(html);
        assertThat(matcher.find()).as("an option with value=%s must be rendered", value).isTrue();
        return matcher.group();
    }
}
