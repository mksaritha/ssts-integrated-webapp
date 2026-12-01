package org.sstamilschool.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import org.sstamilschool.controller.LoginController;
import org.sstamilschool.controller.ParentAuthController;
import org.sstamilschool.dto.RegisterRequest;
import org.sstamilschool.service.EmailService;
import org.sstamilschool.service.FeatureFlagService;
import org.sstamilschool.service.ParentRegistrationService;
import org.sstamilschool.service.PasswordResetService;

/**
 * The parent module's HTTP surface: {@code /parent/login} and
 * {@code /parent/register}.
 *
 * <p>{@code @WebMvcTest} renders the real template, so these assertions are on
 * markup, not just on a view name -- a Thymeleaf expression that breaks is
 * invisible to a status/view assertion alone.
 */
@WebMvcTest({ParentAuthController.class, LoginController.class})
@Import(TestSecurityConfig.class)
class ParentAuthControllerTest {

    @Autowired MockMvc mvc;

    @MockitoBean ParentRegistrationService registrationService;
    // LoginController is in this slice only for the legacy /register redirect, but
    // it still injects these two, so they have to be present.
    @MockitoBean PasswordResetService passwordResetService;
    @MockitoBean EmailService emailService;
    // Loaded because CommonModelAdvice (a @ControllerAdvice) is in every slice.
    @MockitoBean FeatureFlagService featureFlagService;

    @BeforeEach
    void releaseEveryModule() {
        FeatureFlagTestSupport.allReleased(featureFlagService);
    }

    // ---------- login ----------

    @Test
    void parentLoginRendersItsOwnBrandedPage() throws Exception {
        mvc.perform(get("/parent/login"))
                .andExpect(status().isOk())
                .andExpect(view().name("parent/login"))
                // parent-branded, not the staff form
                .andExpect(content().string(containsString("Parent login")))
                .andExpect(content().string(containsString("Parent login")))
                .andExpect(content().string(not(containsString("Welcome back to SSTS"))));
    }

    @Test
    void parentLoginPostsToTheSharedLoginEndpointWithTheParentMarker() throws Exception {
        // One credential store, one password encoder: the parent page posts to the
        // same /login. The parentLogin marker is what makes a FAILED attempt come
        // back here instead of to the staff form.
        mvc.perform(get("/parent/login"))
                .andExpect(content().string(containsString("action=\"/login\"")))
                .andExpect(content().string(containsString("name=\"parentLogin\"")));
    }

    @Test
    void parentLoginShowsTheRegistrationLinkToTheParentModule() throws Exception {
        mvc.perform(get("/parent/login"))
                .andExpect(content().string(containsString("/parent/register")));
    }

    @Test
    void parentLoginShowsTheErrorAfterAFailedAttempt() throws Exception {
        mvc.perform(get("/parent/login").param("error", ""))
                .andExpect(status().isOk())
                .andExpect(model().attribute("error", containsString("Invalid username or password")));
    }

    @Test
    void parentLoginConfirmsASuccessfulRegistration() throws Exception {
        mvc.perform(get("/parent/login").param("registered", ""))
                .andExpect(status().isOk())
                .andExpect(model().attribute("message", containsString("Your account was created")));
    }

    // ---------- registration ----------

    @Test
    void parentRegisterRendersTheHouseholdForm() throws Exception {
        mvc.perform(get("/parent/register"))
                .andExpect(status().isOk())
                .andExpect(view().name("parent/register"))
                .andExpect(model().attributeExists("parentRegisterForm"))
                .andExpect(content().string(containsString("Register your family")))
                // both parents, the shared address, and the household-only fields
                .andExpect(content().string(containsString("Second parent's full name")))
                .andExpect(content().string(containsString("Emergency contact")))
                .andExpect(content().string(containsString("Address line 1")));
    }

    @Test
    void parentRegisterTellsStaffAndAdminsToUseTheOtherLogin() throws Exception {
        mvc.perform(get("/parent/register"))
                .andExpect(content().string(containsString("staff login")));
    }

    @Test
    void aValidRegistrationRedirectsToTheParentLogin() throws Exception {
        mvc.perform(post("/parent/register")
                        .param("fullName", "Meena Kumaran")
                        .param("username", "meena_parent")
                        .param("email", "meena@example.com")
                        .param("password", "correct-horse")
                        .param("confirmPassword", "correct-horse").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/parent/login?registered"));
    }

    @Test
    void rejectsABlankUsernameAndSaysSo() throws Exception {
        mvc.perform(post("/parent/register")
                        .param("fullName", "Meena Kumaran")
                        .param("username", "")
                        .param("email", "meena@example.com")
                        .param("password", "correct-horse")
                        .param("confirmPassword", "correct-horse").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(view().name("parent/register"))
                .andExpect(model().attributeHasFieldErrors("parentRegisterForm", "username"))
                // must NOT reach the service
                .andExpect(content().string(containsString("Username is required")));
        verify(registrationService, never()).registerParent(any(RegisterRequest.class));
    }

    @Test
    void rejectsAMalformedEmail() throws Exception {
        mvc.perform(post("/parent/register")
                        .param("fullName", "Meena Kumaran")
                        .param("username", "meena_parent")
                        .param("email", "not-an-email")
                        .param("password", "correct-horse")
                        .param("confirmPassword", "correct-horse").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("parentRegisterForm", "email"));
    }

    @Test
    void rejectsATooShortPassword() throws Exception {
        mvc.perform(post("/parent/register")
                        .param("fullName", "Meena Kumaran")
                        .param("username", "meena_parent")
                        .param("email", "meena@example.com")
                        .param("password", "short")
                        .param("confirmPassword", "short").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("parentRegisterForm", "password"));
        verify(registrationService, never()).registerParent(any(RegisterRequest.class));
    }

    @Test
    void rejectsAPhoneThatTheDatabaseCheckWouldRefuse() throws Exception {
        // chk_ssts_families_phones only allows digits and + ( ) . - -- a phone
        // carrying letters would be a raw 500 without this.
        mvc.perform(post("/parent/register")
                        .param("fullName", "Meena Kumaran")
                        .param("username", "meena_parent")
                        .param("email", "meena@example.com")
                        .param("password", "correct-horse")
                        .param("confirmPassword", "correct-horse")
                        .param("phone", "call-me-maybe").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("parentRegisterForm", "phone"));
    }

    @Test
    void showsTheServiceRejectionAndKeepsWhatWasTyped() throws Exception {
        when(registrationService.registerParent(any()))
                .thenThrow(new IllegalArgumentException("That username is already taken."));

        mvc.perform(post("/parent/register")
                        .param("fullName", "Meena Kumaran")
                        .param("username", "meena_parent")
                        .param("email", "meena@example.com")
                        .param("password", "correct-horse")
                        .param("confirmPassword", "correct-horse").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(view().name("parent/register"))
                .andExpect(model().attribute("error", "That username is already taken."))
                // th:field must repopulate so the parent does not retype everything
                .andExpect(content().string(containsString("value=\"meena_parent\"")))
                .andExpect(content().string(containsString("That username is already taken.")));
    }

    // ---------- the legacy URL ----------

    @Test
    void theOldRegisterUrlRedirectsToTheParentModule() throws Exception {
        // /register used to render its own copy of the form. It now redirects, so
        // old bookmarks work and there is only ever ONE registration form.
        mvc.perform(get("/register"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/parent/register"));
    }

    // ------------------------------------------------------------ volunteering

    /**
     * The volunteering section must actually RENDER, with every area offered.
     * A @WebMvcTest resolves the template, so a broken Thymeleaf expression or a
     * missing model attribute fails here rather than in production.
     */
    @Test
    void parentRegisterOffersTheVolunteerOptInAndEveryArea() throws Exception {
        String html = mvc.perform(get("/parent/register"))
                .andExpect(model().attributeExists("volunteerAreaOptions"))
                .andReturn().getResponse().getContentAsString();

        org.assertj.core.api.Assertions.assertThat(html)
                .contains("wantsToVolunteer")
                .contains("I would like to volunteer")
                .contains("volunteerAreas")
                // every slug in the vocabulary, with its human label
                .contains("teaching_tamil").contains("Teaching Tamil")
                .contains("kitchen").contains("Kitchen &amp; food service")
                .contains("events").contains("Events &amp; decorations")
                .contains("transport").contains("Transport &amp; driving")
                .contains("fundraising").contains("Fundraising")
                .contains("administration").contains("Admin &amp; office");
    }

    /**
     * The OFFER and the EMAIL OPT-IN are separate controls. If this ever fails
     * because the form renders one checkbox for both, the two answers have been
     * merged and a parent can no longer say "yes to helping, no to emails".
     */
    @Test
    void theVolunteerOfferAndTheEmailOptInAreDistinctControls() throws Exception {
        String html = mvc.perform(get("/parent/register"))
                .andReturn().getResponse().getContentAsString();

        org.assertj.core.api.Assertions.assertThat(html)
                .contains("id=\"wantsToVolunteer\"")
                .contains("id=\"receiveVolunteerUpdates\"");
    }

    /**
     * A vocabulary rejection must come back as a RE-RENDERED form carrying the
     * message, not a 500 from the DB CHECK.
     *
     * <p>Note what is and is not under test here. The service is a mock, so this
     * cannot prove the area vocabulary is enforced -- that is
     * ParentRegistrationServiceTest's job. What this pins is the controller's
     * half of the contract: an IllegalArgumentException becomes a readable,
     * re-rendered form that still offers the valid areas, so the parent can
     * correct the tick instead of losing everything they typed.
     */
    @Test
    void anUnknownVolunteeringAreaComesBackAsAReadableError() throws Exception {
        when(registrationService.registerParent(any()))
                .thenThrow(new IllegalArgumentException(
                        "\"driving\" is not a volunteering area we offer. Choose from: "
                                + "teaching_tamil, kitchen, events, transport, fundraising, administration."));

        mvc.perform(post("/parent/register").with(csrf())
                        .param("fullName", "Meena Kumaran")
                        .param("username", "meena_parent")
                        .param("email", "meena@example.com")
                        .param("password", "correct-horse")
                        .param("confirmPassword", "correct-horse")
                        .param("wantsToVolunteer", "true")
                        .param("volunteerAreas", "driving"))
                .andExpect(status().isOk())
                .andExpect(view().name("parent/register"))
                // the offending value AND the valid alternatives
                .andExpect(content().string(containsString("driving")))
                .andExpect(content().string(containsString("teaching_tamil")))
                // the areas are re-offered, so the parent can just retick
                .andExpect(model().attributeExists("volunteerAreaOptions"))
                .andExpect(content().string(containsString("Transport &amp; driving")));
    }

    /** A ticked area must reach the service, and the offer must gate it. */
    @Test
    void aParentOfferToVolunteerReachesTheService() throws Exception {
        mvc.perform(post("/parent/register").with(csrf())
                        .param("fullName", "Meena Kumaran")
                        .param("username", "meena_parent")
                        .param("email", "meena@example.com")
                        .param("password", "correct-horse")
                        .param("confirmPassword", "correct-horse")
                        .param("wantsToVolunteer", "true")
                        .param("volunteerAreas", "teaching_tamil", "events"))
                .andExpect(redirectedUrl("/parent/login?registered"));

        org.mockito.ArgumentCaptor<RegisterRequest> captor =
                org.mockito.ArgumentCaptor.forClass(RegisterRequest.class);
        verify(registrationService).registerParent(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().isWantsToVolunteer()).isTrue();
        org.assertj.core.api.Assertions.assertThat(captor.getValue().getVolunteerAreas())
                .containsExactly("teaching_tamil", "events");
    }
}
