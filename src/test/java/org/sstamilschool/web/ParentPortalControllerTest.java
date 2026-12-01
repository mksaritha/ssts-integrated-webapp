package org.sstamilschool.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import org.sstamilschool.controller.ParentPortalController;
import org.sstamilschool.model.SstsUser;
import org.sstamilschool.service.FeatureFlagService;
import org.sstamilschool.service.ParentVolunteeringService;

/**
 * @WebMvcTest slice for the parent's volunteering self-service page.
 *
 * <p>The security assertions here are the reason this class exists. This is the
 * first screen where a LOGGED-IN, NON-privileged user writes to their own database
 * row, so the things that must hold are:
 * it requires authentication, it never touches another account, it is scoped to
 * parents, and a bad area is a message rather than a 500.
 */
@WebMvcTest(ParentPortalController.class)
@Import(TestSecurityConfig.class)
class ParentPortalControllerTest {

    @BeforeEach
    void releaseEveryModule() {
        FeatureFlagTestSupport.allReleased(featureFlagService);
    }

    @Autowired MockMvc mvc;

    @MockitoBean ParentVolunteeringService volunteeringService;
    @MockitoBean FeatureFlagService featureFlagService;

    /**
     * TestSecurityConfig permits every URL, so these tests prove the CONTROLLER's own
     * guard rather than the security chain. The chain's
     * {@code .requestMatchers("/parent/volunteering").authenticated()} is a separate
     * layer, covered by the full-context suite.
     */

    /**
     * A principal that really IS an SstsUser, which is what the controller casts
     * to. Built with authentication(...) rather than user(...), because user(...)
     * produces a principal of type User -- and this controller resolves the account
     * the same way DashboardController does, by casting the principal to SstsUser.
     * Writing to SecurityContextHolder directly does not work either: the security
     * filter replaces the context per request, so the value never survives.
     */
    private static org.springframework.test.web.servlet.request.RequestPostProcessor parentPrincipal(
            long id, String userType) {
        SstsUser u = new SstsUser();
        u.setId(id);
        u.setFullName("Meena Kumaran");
        u.setUserType(userType);
        return org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                .authentication(new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        u, null, u.getAuthorities()));
    }

    private static SstsUser meena(boolean wants, String areas) {
        SstsUser u = new SstsUser();
        u.setId(7L);
        u.setFullName("Meena Kumaran");
        u.setUserType("parent");
        u.setWantsToVolunteer(wants);
        u.setVolunteerAreas(areas);
        return u;
    }

    // ------------------------------------------------------------------- page

    /**
     * The page must render the ROW, not the session principal. The principal here
     * deliberately carries the DEFAULT answer (wantsToVolunteer = false) while the
     * stored row says the opposite, which is exactly the state a parent is in after
     * saving an answer: their session copy is a snapshot from login time and is
     * stale until they log in again. Rendering the principal would show the old
     * answer on the very redirect that follows the save.
     */
    @Test
    void thePageRendersTheCurrentAnswerAndEveryArea() throws Exception {
        when(volunteeringService.findForUser(7L)).thenReturn(meena(true, "teaching_tamil"));

        mvc.perform(get("/parent/volunteering").with(parentPrincipal(7L, "parent")))
                .andExpect(status().isOk())
                .andExpect(view().name("parent/volunteering"))
                .andExpect(model().attributeExists("volunteerAreaOptions"))
                .andExpect(content().string(containsString("willing to volunteer")))
                .andExpect(content().string(containsString("teaching_tamil")))
                .andExpect(content().string(containsString("Teaching Tamil")))
                .andExpect(content().string(containsString("administration")));
    }

    /**
     * The page must say so when the parent is NOT a volunteer. A blank form alone
     * cannot be distinguished from "here is your saved answer", which invites a
     * parent to submit an empty form and silently withdraw.
     */
    @Test
    void thePageSaysWhenTheParentIsNotAVolunteer() throws Exception {
        when(volunteeringService.findForUser(7L)).thenReturn(meena(false, null));

        mvc.perform(get("/parent/volunteering").with(parentPrincipal(7L, "parent")))
                .andExpect(content().string(containsString("not</strong> currently listed")));
    }

    /**
     * Staff and admins are redirected to their own dashboard rather than shown a
     * page about volunteering. Staff volunteering belongs to /superadmin/team.
     */
    @Test
    void aNonParentIsRedirectedToTheirOwnDashboard() throws Exception {
        mvc.perform(get("/parent/volunteering").with(parentPrincipal(3L, "staff")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));

        // Reading the caller's own row to decide the guard is expected -- that is the
        // row the redirect is based on. Writing is not: a non-parent must not be able
        // to change a volunteering answer through this page.
        verify(volunteeringService, never()).updateVolunteering(any(), anyBoolean(), anyList());
    }

    // ------------------------------------------------------------------- save

    @Test
    void aParentCanOptIn() throws Exception {
        mvc.perform(post("/parent/volunteering").with(csrf()).with(parentPrincipal(7L, "parent"))
                        .param("wantsToVolunteer", "true")
                        .param("volunteerAreas", "teaching_tamil", "events"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/parent/volunteering"))
                .andExpect(flash().attributeExists("message"));

        // The id comes from the PRINCIPAL, never from a posted parameter.
        verify(volunteeringService).updateVolunteering(eq(7L), eq(true), eq(List.of("teaching_tamil", "events")));
    }

    /**
     * An unchecked checkbox is simply absent from the POST, so the absent case is
     * the normal "off" answer -- not an error, and not a silent no-op.
     */
    @Test
    void omittingTheCheckboxMeansOptingOut() throws Exception {
        mvc.perform(post("/parent/volunteering").with(csrf()).with(parentPrincipal(7L, "parent")))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("message"));

        verify(volunteeringService).updateVolunteering(eq(7L), eq(false), eq(List.of()));
    }

    /**
     * The mass-assignment guard, stated as a test. A crafted POST carrying someone
     * else's id must not change anyone: there is no id parameter, and the service
     * call is asserted against the principal's own id.
     */
    @Test
    void aPostedIdCannotRetargetTheUpdateOntoAnotherAccount() throws Exception {
        mvc.perform(post("/parent/volunteering").with(csrf()).with(parentPrincipal(7L, "parent"))
                        .param("wantsToVolunteer", "true")
                        .param("volunteerAreas", "events")
                        // attacker-controlled attempts to aim the write elsewhere
                        .param("id", "999")
                        .param("userId", "999")
                        .param("user.id", "999"))
                .andExpect(status().is3xxRedirection());

        verify(volunteeringService).updateVolunteering(eq(7L), eq(true), eq(List.of("events")));
        verify(volunteeringService, never()).updateVolunteering(eq(999L), anyBoolean(), anyList());
    }

    /** An unknown area is a readable flash, never a bare 500. */
    @Test
    void anUnknownAreaComesBackAsAReadableMessage() throws Exception {
        when(volunteeringService.updateVolunteering(eq(7L), anyBoolean(), anyList()))
                .thenThrow(new IllegalArgumentException(
                        "\"driving\" is not a volunteering area we offer. Choose from: teaching_tamil, kitchen, ..."));

        mvc.perform(post("/parent/volunteering").with(csrf()).with(parentPrincipal(7L, "parent"))
                        .param("wantsToVolunteer", "true")
                        .param("volunteerAreas", "driving"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/parent/volunteering"))
                .andExpect(flash().attribute("error", containsString("driving")));
    }

    @Test
    void aNonParentCannotPostToThePageEither() throws Exception {
        mvc.perform(post("/parent/volunteering").with(csrf()).with(parentPrincipal(3L, "staff"))
                        .param("wantsToVolunteer", "true"))
                .andExpect(redirectedUrl("/dashboard"));

        verify(volunteeringService, never()).updateVolunteering(any(), anyBoolean(), anyList());
    }

    /**
     * The form must be a POST with a CSRF token, not a GET link -- this writes to
     * the database and there is no idempotency to rely on.
     */
    @Test
    void theSaveIsAFormPostWithACsrfToken() throws Exception {
        when(volunteeringService.findForUser(7L)).thenReturn(meena(false, null));

        String html = mvc.perform(get("/parent/volunteering").with(parentPrincipal(7L, "parent")))
                .andReturn().getResponse().getContentAsString();

        org.assertj.core.api.Assertions.assertThat(html)
                .contains("action=\"/parent/volunteering\"")
                .contains("method=\"post\"")
                .contains("name=\"_csrf\"")
                // and it must not offer a GET shortcut
                .doesNotContain("href=\"/parent/volunteering?");
    }

    /** The dead-link guard still holds now the card points here instead. */
    @Test
    void thePageLinksToNoDeadPaths() throws Exception {
        when(volunteeringService.findForUser(7L)).thenReturn(meena(false, null));

        String html = mvc.perform(get("/parent/volunteering").with(parentPrincipal(7L, "parent")))
                .andReturn().getResponse().getContentAsString();

        org.assertj.core.api.Assertions.assertThat(html)
                .doesNotContain("href=\"/volunteer\"")
                .doesNotContain("href=\"/announcements\"")
                .contains("href=\"/dashboard\"");
    }
}