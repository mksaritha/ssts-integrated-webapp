package org.sstamilschool.web;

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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import org.sstamilschool.controller.LocationAdminController;
import org.sstamilschool.model.SstsLocation;
import org.sstamilschool.service.FeatureFlagService;
import org.sstamilschool.service.LocationService;
import org.sstamilschool.util.SchoolTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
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
 * @WebMvcTest slice for the locations module.
 *
 * <p>The @WebMvcTest beans are mocks, so nothing here touches Postgres: the
 * point is the request cycle, the flash messages, and the two rules that would
 * otherwise surface as a bare 500 -- a blank required field and an end date that
 * precedes the start date.
 */
@WebMvcTest(LocationAdminController.class)
@Import(TestSecurityConfig.class)
class LocationAdminControllerTest {

    @Autowired MockMvc mvc;

    @MockitoBean LocationService locationService;
    @MockitoBean FeatureFlagService featureFlagService;

    private static final RequestPostProcessor SUPER_ADMIN = user("ssts_admin").roles("SUPER_ADMIN");

    @BeforeEach
    void stubEveryModuleAsReleased() {
        FeatureFlagTestSupport.allReleased(featureFlagService);
    }

    private static SstsLocation location(long id, String name) {
        SstsLocation location = new SstsLocation();
        location.setId(id);
        location.setName(name);
        location.setStartDate(LocalDate.parse("2024-08-01"));
        location.setStreet("4896 N Peachtree Rd");
        location.setCity("Dunwoody");
        location.setState("GA");
        location.setZip("30338");
        location.setPhone1("(770) 555-0100");
        location.setFacilityPoc("K. Raman");
        location.setIsActive(true);
        return location;
    }

    // ------------------------------------------------------------------ list

    @Test
    void listRendersEveryLocationWithItsAddressAndContact() throws Exception {
        when(locationService.findAll()).thenReturn(List.of(location(1L, "Dunwoody Campus")));

        mvc.perform(get("/superadmin/locations").with(SUPER_ADMIN))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/locations/list"))
                .andExpect(content().string(containsString("Dunwoody Campus")))
                .andExpect(content().string(containsString("Dunwoody")))
                .andExpect(content().string(containsString("(770) 555-0100")))
                .andExpect(content().string(containsString("K. Raman")))
                .andExpect(content().string(containsString("Active")));
    }

    @Test
    void listSaysSoWhenThereAreNoneYet() throws Exception {
        when(locationService.findAll()).thenReturn(List.of());

        mvc.perform(get("/superadmin/locations").with(SUPER_ADMIN))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No locations yet")));
    }

    @Test
    void aDeactivatedLocationIsLabelledRatherThanHidden() throws Exception {
        SstsLocation retired = location(2L, "Marietta Annex");
        retired.setIsActive(false);
        retired.setEndDate(LocalDate.parse("2026-06-30"));
        when(locationService.findAll()).thenReturn(List.of(retired));

        mvc.perform(get("/superadmin/locations").with(SUPER_ADMIN))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("(retired)")))
                .andExpect(content().string(containsString("Deactivated")));
    }

    // ------------------------------------------------------------------ form

    @Test
    void newFormDefaultsTheStartDateToTheSchoolToday() throws Exception {
        mvc.perform(get("/superadmin/locations/new").with(SUPER_ADMIN))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/locations/form"))
                // Not LocalDate.now(): the server runs UTC on Render and would
                // pre-date a site opened this evening by a day.
                .andExpect(content().string(containsString(SchoolTime.today().toString())));
    }

    @Test
    void editFormPrefillsEveryField() throws Exception {
        when(locationService.findById(1L)).thenReturn(Optional.of(location(1L, "Dunwoody Campus")));

        mvc.perform(get("/superadmin/locations/1/edit").with(SUPER_ADMIN))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/locations/form"))
                .andExpect(content().string(containsString("Edit location")))
                .andExpect(content().string(containsString("4896 N Peachtree Rd")))
                // The form posts back to the path variable, not to a bound id.
                .andExpect(content().string(containsString("action=\"/superadmin/locations/1\"")));
    }

    @Test
    void editingAMissingLocationRedirectsToTheList() throws Exception {
        when(locationService.findById(404L)).thenReturn(Optional.empty());

        mvc.perform(get("/superadmin/locations/404/edit").with(SUPER_ADMIN))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/locations"))
                .andExpect(flash().attributeExists("error"));
    }

    // ---------------------------------------------------------------- create

    @Test
    void createSavesTheLocationAndRedirects() throws Exception {
        mvc.perform(post("/superadmin/locations").with(SUPER_ADMIN).with(csrf())
                        .param("name", "Roswell Campus")
                        .param("startDate", "2026-08-01")
                        .param("street", "1234 Some St")
                        .param("city", "Roswell")
                        .param("state", "GA")
                        .param("zip", "30075")
                        .param("phone1", "678-555-0100")
                        .param("facilityPoc", "A. Kumar"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/locations"))
                .andExpect(flash().attribute("message", "Location created."));

        ArgumentCaptor<SstsLocation> captor = ArgumentCaptor.forClass(SstsLocation.class);
        verify(locationService).save(captor.capture());
        assertThat(captor.getValue().getName()).isEqualTo("Roswell Campus");
        assertThat(captor.getValue().getStartDate()).isEqualTo(LocalDate.parse("2026-08-01"));
        assertThat(captor.getValue().getFacilityPoc()).isEqualTo("A. Kumar");
    }

    @Test
    void aBlankRequiredFieldBecomesAFlashNotA500() throws Exception {
        mvc.perform(post("/superadmin/locations").with(SUPER_ADMIN).with(csrf())
                        .param("name", "  ")
                        .param("street", "1234 Some St")
                        .param("city", "Roswell")
                        .param("state", "GA")
                        .param("zip", "30075")
                        .param("phone1", "678-555-0100")
                        .param("facilityPoc", "A. Kumar"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/locations/new"))
                .andExpect(flash().attributeExists("error"));

        verify(locationService, never()).save(any(SstsLocation.class));
    }

    @Test
    void anEndDateBeforeTheStartDateIsRefusedBeforeTheDatabaseSeesIt() throws Exception {
        mvc.perform(post("/superadmin/locations").with(SUPER_ADMIN).with(csrf())
                        .param("name", "Roswell Campus")
                        .param("startDate", "2026-08-01")
                        .param("endDate", "2026-01-01")
                        .param("street", "1234 Some St")
                        .param("city", "Roswell")
                        .param("state", "GA")
                        .param("zip", "30075")
                        .param("phone1", "678-555-0100")
                        .param("facilityPoc", "A. Kumar"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/locations/new"))
                .andExpect(flash().attributeExists("error"));

        verify(locationService, never()).save(any(SstsLocation.class));
    }

    /**
     * chk_ssts_locations_active_consistent refuses is_active = false with no end
     * date, so unticking Active without dating the retirement has to be a
     * message rather than a constraint violation.
     */
    @Test
    void deactivatingWithoutAnEndDateIsRefusedWithAReadableMessage() throws Exception {
        mvc.perform(post("/superadmin/locations").with(SUPER_ADMIN).with(csrf())
                        .param("name", "Roswell Campus")
                        .param("startDate", "2026-08-01")
                        .param("street", "1234 Some St")
                        .param("city", "Roswell")
                        .param("state", "GA")
                        .param("zip", "30075")
                        .param("phone1", "678-555-0100")
                        .param("facilityPoc", "A. Kumar")
                        .param("isActive", "false"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/locations/new"))
                .andExpect(flash().attribute("error",
                        "A location can only be deactivated by giving it an end date."));

        verify(locationService, never()).save(any(SstsLocation.class));
    }

    @Test
    void aPhoneValueTheColumnCheckWouldRefuseBecomesAFlash() throws Exception {
        mvc.perform(post("/superadmin/locations").with(SUPER_ADMIN).with(csrf())
                        .param("name", "Roswell Campus")
                        .param("startDate", "2026-08-01")
                        .param("street", "1234 Some St")
                        .param("city", "Roswell")
                        .param("state", "GA")
                        .param("zip", "30075")
                        .param("phone1", "call the office")
                        .param("facilityPoc", "A. Kumar"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));

        verify(locationService, never()).save(any(SstsLocation.class));
    }

    /** uq_ssts_locations_name is a check-then-act race the database still decides. */
    @Test
    void aDuplicateNameBecomesAFlashNotA500() throws Exception {
        when(locationService.save(any(SstsLocation.class)))
                .thenThrow(new DataIntegrityViolationException("uq_ssts_locations_name"));

        mvc.perform(post("/superadmin/locations").with(SUPER_ADMIN).with(csrf())
                        .param("name", "Dunwoody Campus")
                        .param("startDate", "2026-08-01")
                        .param("street", "1234 Some St")
                        .param("city", "Roswell")
                        .param("state", "GA")
                        .param("zip", "30075")
                        .param("phone1", "678-555-0100")
                        .param("facilityPoc", "A. Kumar"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/locations/new"))
                .andExpect(flash().attributeExists("error"));
    }

    // ---------------------------------------------------------------- update

    @Test
    void updateWritesOntoTheStoredRowAndRedirects() throws Exception {
        when(locationService.findById(1L)).thenReturn(Optional.of(location(1L, "Dunwoody Campus")));

        mvc.perform(post("/superadmin/locations/1").with(SUPER_ADMIN).with(csrf())
                        .param("name", "Dunwoody Campus")
                        .param("startDate", "2024-08-01")
                        .param("street", "4900 N Peachtree Rd")
                        .param("city", "Dunwoody")
                        .param("state", "GA")
                        .param("zip", "30338")
                        .param("phone1", "(770) 555-0199")
                        .param("facilityPoc", "K. Raman"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/locations"))
                .andExpect(flash().attribute("message", "Location updated."));

        ArgumentCaptor<SstsLocation> captor = ArgumentCaptor.forClass(SstsLocation.class);
        verify(locationService).save(captor.capture());
        SstsLocation saved = captor.getValue();
        // The saved object is the LOADED row, so the id stays server-owned even
        // though a crafted POST could post one.
        assertThat(saved.getId()).isEqualTo(1L);
        assertThat(saved.getStreet()).isEqualTo("4900 N Peachtree Rd");
        assertThat(saved.getPhone1()).isEqualTo("(770) 555-0199");
    }

    @Test
    void aPostedIdCannotRetargetTheUpdateOntoAnotherRow() throws Exception {
        when(locationService.findById(1L)).thenReturn(Optional.of(location(1L, "Dunwoody Campus")));

        mvc.perform(post("/superadmin/locations/1").with(SUPER_ADMIN).with(csrf())
                        .param("id", "2")
                        .param("name", "Hijacked")
                        .param("startDate", "2024-08-01")
                        .param("street", "1234 Some St")
                        .param("city", "Dunwoody")
                        .param("state", "GA")
                        .param("zip", "30338")
                        .param("phone1", "(770) 555-0100")
                        .param("facilityPoc", "K. Raman"))
                .andExpect(status().is3xxRedirection());

        ArgumentCaptor<SstsLocation> captor = ArgumentCaptor.forClass(SstsLocation.class);
        verify(locationService).save(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(1L);
    }

    @Test
    void aFailedUpdateReturnsToTheEditForm() throws Exception {
        when(locationService.findById(1L)).thenReturn(Optional.of(location(1L, "Dunwoody Campus")));

        mvc.perform(post("/superadmin/locations/1").with(SUPER_ADMIN).with(csrf())
                        .param("name", "")
                        .param("startDate", "2024-08-01"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/locations/1/edit"))
                .andExpect(flash().attributeExists("error"));

        verify(locationService, never()).save(any(SstsLocation.class));
    }

    @Test
    void updatingAMissingRowReportsAnErrorRatherThanInsertingOne() throws Exception {
        when(locationService.findById(404L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/locations/404").with(SUPER_ADMIN).with(csrf())
                        .param("name", "Ghost Campus")
                        .param("startDate", "2026-08-01")
                        .param("street", "1234 Some St")
                        .param("city", "Roswell")
                        .param("state", "GA")
                        .param("zip", "30075")
                        .param("phone1", "678-555-0100")
                        .param("facilityPoc", "A. Kumar"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/locations"))
                .andExpect(flash().attributeExists("error"));

        verify(locationService, never()).save(any(SstsLocation.class));
    }

    // ---------------------------------------------------------------- delete

    @Test
    void deleteRemovesTheLocation() throws Exception {
        when(locationService.findById(1L)).thenReturn(Optional.of(location(1L, "Dunwoody Campus")));

        mvc.perform(post("/superadmin/locations/1/delete").with(SUPER_ADMIN).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/locations"))
                .andExpect(flash().attribute("message", "Location deleted."));

        verify(locationService).deleteById(1L);
    }

    @Test
    void deletingAMissingLocationReportsAnError() throws Exception {
        when(locationService.findById(404L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/locations/404/delete").with(SUPER_ADMIN).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/locations"))
                .andExpect(flash().attribute("error", "Location not found."));

        verify(locationService, never()).deleteById(eq(404L));
    }

    /** ssts_classrooms.location_id is ON DELETE RESTRICT. */
    @Test
    void aLocationThatStillHasClassroomsPointsAtDeactivation() throws Exception {
        when(locationService.findById(1L)).thenReturn(Optional.of(location(1L, "Dunwoody Campus")));
        doThrow(new DataIntegrityViolationException("fk_ssts_classrooms_location"))
                .when(locationService).deleteById(1L);

        mvc.perform(post("/superadmin/locations/1/delete").with(SUPER_ADMIN).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/locations"))
                .andExpect(flash().attribute("error",
                        "That location still has classrooms. Deactivate it instead of deleting it."));
    }

    // ---------------------------------------------------------- authorization

    @Test
    void aPlainAdminIsRefusedTheLocationsModule() throws Exception {
        mvc.perform(get("/superadmin/locations").with(user("plain").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }
}