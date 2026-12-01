package org.sstamilschool.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import org.sstamilschool.dto.RegisterRequest;
import org.sstamilschool.model.SstsRole;
import org.sstamilschool.model.SstsUser;
import org.sstamilschool.repository.SstsRoleRepository;
import org.sstamilschool.repository.SstsUserRepository;

/**
 * The parent registration rules.
 *
 * <p>Two things are load-bearing here and neither is obvious from the code:
 * a parent must never be able to choose their own role or userType, and the
 * family row must be created in the same transaction as the user row. Both are
 * asserted below.
 */
@ExtendWith(MockitoExtension.class)
class ParentRegistrationServiceTest {

    @Mock SstsUserRepository userRepository;
    @Mock SstsRoleRepository roleRepository;
    @Mock ParentService parentService;

    /** A real encoder, not a mock: registerParent must actually produce a usable hash. */
    PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    ParentRegistrationService service;

    @BeforeEach
    void setUp() {
        service = new ParentRegistrationService(userRepository, roleRepository, passwordEncoder, parentService);
    }


    /** SstsRole only has a no-arg constructor, so build the seeded role explicitly. */
    private static SstsRole role(String name) {
        SstsRole role = new SstsRole();
        role.setName(name);
        return role;
    }

    private RegisterRequest validRequest() {
        RegisterRequest r = new RegisterRequest();
        r.setFullName("Meena Kumaran");
        r.setUsername("meena_parent");
        r.setEmail("meena@example.com");
        r.setPassword("correct-horse");
        r.setConfirmPassword("correct-horse");
        return r;
    }

    private void stubHappyPath() {
        when(roleRepository.findByName("read_only"))
                .thenReturn(Optional.of(role("read_only")));
        when(userRepository.save(any(SstsUser.class))).thenAnswer(inv -> {
            SstsUser u = inv.getArgument(0);
            u.setId(42L);
            return u;
        });
    }

    @Test
    void createsAParentAccountWithTheLowestPrivilegeRole() {
        stubHappyPath();

        SstsUser saved = service.registerParent(validRequest());

        assertEquals("parent", saved.getUserType(), "registration must always be a parent");
        assertNotNull(saved.getRole());
        assertEquals("read_only", saved.getRole().getName(),
                "a parent must get the seeded lowest-privilege role");
        assertTrue(saved.isActive());
        assertFalse(saved.isEmailVerified(), "a self-registered email is not verified");
        assertNotNull(saved.getPasswordHash());
        assertTrue(passwordEncoder.matches("correct-horse", saved.getPasswordHash()),
                "the stored value must be a real BCrypt hash, not the raw password");
    }

    @Test
    void neverWritesTheParentContactBlockOntoTheUserRow() {
        stubHappyPath();
        RegisterRequest r = validRequest();
        r.setPhone("6785551234");
        r.setAddressLine1("12 Kolam St");
        r.setCity("Atlanta");

        SstsUser saved = service.registerParent(r);

        // ssts_families owns a parent's phone and address; UserAdminService refuses
        // to write them for user_type='parent'. Writing them here too is what let
        // the two paths disagree.
        assertTrue(saved.getPhone() == null || saved.getPhone().isEmpty(),
                "phone must not land on ssts_users for a parent");
        assertTrue(saved.getAddressLine1() == null || saved.getAddressLine1().isEmpty(),
                "address must not land on ssts_users for a parent");
        verify(parentService).createFamilyForNewParent(saved, r);
    }

    @Test
    void createsTheFamilyInTheSameCallAsTheUser() {
        stubHappyPath();
        RegisterRequest r = validRequest();

        service.registerParent(r);

        // A parent account with no family is the state every previously-registered
        // parent was left in, because nothing created one.
        verify(parentService).createFamilyForNewParent(any(SstsUser.class), any(RegisterRequest.class));
    }

    @Test
    void rejectsMismatchedPasswordsBeforeTouchingTheDatabase() {
        RegisterRequest r = validRequest();
        r.setConfirmPassword("something-else");

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> service.registerParent(r));

        assertTrue(e.getMessage().contains("do not match"));
        verify(userRepository, never()).save(any());
        verify(parentService, never()).createFamilyForNewParent(any(), any());
    }

    @Test
    void rejectsASecondParentEmailWithNoName() {
        // No stubHappyPath() here on purpose: the rule must refuse BEFORE any
        // repository work, so nothing is stubbed and nothing is called.
        RegisterRequest r = validRequest();
        r.setParent2Email("spouse@example.com");   // email but no name

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> service.registerParent(r));

        assertTrue(e.getMessage().contains("second parent's name"));
        verify(userRepository, never()).save(any());
    }

    @Test
    void allowsASecondParentNameWithNoEmail() {
        stubHappyPath();
        RegisterRequest r = validRequest();
        r.setParent2FullName("Siva Kumar");        // name but no email is fine

        assertNotNull(service.registerParent(r));
    }

    @Test
    void refusesADuplicateUsername() {
        when(userRepository.existsByUsername("meena_parent")).thenReturn(true);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> service.registerParent(validRequest()));

        assertTrue(e.getMessage().contains("username is already taken"));
        verify(userRepository, never()).save(any());
    }

    @Test
    void refusesADuplicateEmail() {
        when(userRepository.existsByEmail("meena@example.com")).thenReturn(true);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> service.registerParent(validRequest()));

        assertTrue(e.getMessage().contains("email is already registered"));
        verify(userRepository, never()).save(any());
    }

    /**
     * The existsBy checks are a check-then-act race. The UNIQUE index is what
     * actually refuses the second insert, and without translating that into the
     * same friendly message a simultaneous duplicate registration would surface
     * as a raw 500.
     */
    @Test
    void translatesTheUniqueIndexRaceIntoTheSameFriendlyMessage() {
        when(userRepository.existsByUsername("meena_parent")).thenReturn(false, true);
        when(roleRepository.findByName("read_only")).thenReturn(Optional.of(role("read_only")));
        when(userRepository.save(any(SstsUser.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key value violates unique constraint"));

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> service.registerParent(validRequest()));

        assertTrue(e.getMessage().contains("username is already taken"));
    }

    @Test
    void rethrowsAnUnrelatedConstraintViolationRatherThanMisreportingIt() {
        when(userRepository.existsByUsername("meena_parent")).thenReturn(false);
        when(userRepository.existsByEmail("meena@example.com")).thenReturn(false);
        when(roleRepository.findByName("read_only")).thenReturn(Optional.of(role("read_only")));
        when(userRepository.save(any(SstsUser.class)))
                .thenThrow(new DataIntegrityViolationException("chk_ssts_families_phones"));

        // Not a duplicate, so it must NOT be dressed up as one -- the real cause
        // has to reach the caller.
        assertThrows(DataIntegrityViolationException.class, () -> service.registerParent(validRequest()));
    }

    @Test
    void failsLoudlyWhenTheParentRoleIsMissingFromTheDatabase() {
        when(roleRepository.findByName("read_only")).thenReturn(Optional.empty());

        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> service.registerParent(validRequest()));

        assertTrue(e.getMessage().contains("read_only"));
    }

    @Test
    void carriesTheConsentFlagsThrough() {
        stubHappyPath();
        RegisterRequest r = validRequest();
        r.setReceiveNewsletter(true);
        r.setReceiveVolunteerUpdates(false);

        SstsUser saved = service.registerParent(r);

        assertTrue(saved.isReceiveNewsletter());
        assertFalse(saved.isReceiveVolunteerUpdates());
    }

    @Test
    void passesTheWholeRequestToTheFamilySoBothParentsAndTheAddressAreRecorded() {
        stubHappyPath();
        RegisterRequest r = validRequest();
        r.setPhone("6785551234");
        r.setPhone2("6785559999");
        r.setParent2FullName("Siva Kumar");
        r.setParent2Email("siva@example.com");
        r.setAddressLine1("12 Kolam St");
        r.setAddressLine2("Apt 3");

        service.registerParent(r);

        ArgumentCaptor<RegisterRequest> captor = ArgumentCaptor.forClass(RegisterRequest.class);
        verify(parentService).createFamilyForNewParent(any(SstsUser.class), captor.capture());
        RegisterRequest forwarded = captor.getValue();
        assertEquals("6785559999", forwarded.getPhone2());
        assertEquals("Siva Kumar", forwarded.getParent2FullName());
        assertEquals("12 Kolam St", forwarded.getAddressLine1());
    }

    // ------------------------------------------------------------ volunteering

    /**
     * The two volunteering answers are INDEPENDENT. receiveVolunteerUpdates is an
     * email opt-in; wantsToVolunteer is an offer of help. Collapsing them into one
     * field is what this pair of tests exists to prevent: a parent who wants to
     * help but wants no email has to be able to say exactly that.
     */
    @Test
    void aParentCanOfferToHelpWithoutOptingIntoVolunteerEmails() {
        stubHappyPath();
        RegisterRequest r = validRequest();
        r.setWantsToVolunteer(true);
        r.setReceiveVolunteerUpdates(false);
        r.setVolunteerAreas(List.of("teaching_tamil", "events"));

        service.registerParent(r);

        ArgumentCaptor<SstsUser> captor = ArgumentCaptor.forClass(SstsUser.class);
        verify(userRepository).save(captor.capture());
        SstsUser saved = captor.getValue();
        assertTrue(saved.isWantsToVolunteer());
        assertFalse(saved.isReceiveVolunteerUpdates());
        assertEquals("teaching_tamil, events", saved.getVolunteerAreas());
    }

    @Test
    void aParentCanOptIntoVolunteerEmailsWithoutOfferingToHelp() {
        stubHappyPath();
        RegisterRequest r = validRequest();
        r.setReceiveVolunteerUpdates(true);
        r.setWantsToVolunteer(false);

        service.registerParent(r);

        ArgumentCaptor<SstsUser> captor = ArgumentCaptor.forClass(SstsUser.class);
        verify(userRepository).save(captor.capture());
        SstsUser saved = captor.getValue();
        assertTrue(saved.isReceiveVolunteerUpdates());
        assertFalse(saved.isWantsToVolunteer());
    }

    /**
     * Ticking areas WITHOUT ticking the offer must store nothing. The areas are a
     * detail of the offer, not a standing interest -- otherwise a stray tick
     * (or a crafted POST) creates a volunteer lead nobody agreed to.
     */
    @Test
    void areasWithoutTheOfferAreNotStored() {
        stubHappyPath();
        RegisterRequest r = validRequest();
        r.setWantsToVolunteer(false);
        r.setVolunteerAreas(List.of("kitchen", "transport"));

        service.registerParent(r);

        ArgumentCaptor<SstsUser> captor = ArgumentCaptor.forClass(SstsUser.class);
        verify(userRepository).save(captor.capture());
        SstsUser saved = captor.getValue();
        assertFalse(saved.isWantsToVolunteer());
        assertNull(saved.getVolunteerAreas());
    }

    @Test
    void anUnknownVolunteeringAreaIsRefusedByName() {
        // Only the ROLE is stubbed, deliberately not userRepository.save. The
        // service resolves the parent role before it validates the areas, and
        // strict stubs then prove the save never happened: a rejection that still
        // wrote a row would fail here as an unnecessary-stubbing error.
        when(roleRepository.findByName("read_only")).thenReturn(Optional.of(role("read_only")));
        RegisterRequest r = validRequest();
        r.setWantsToVolunteer(true);
        r.setVolunteerAreas(List.of("driving"));

        // Without this the DB CHECK would reject the INSERT and the parent would
        // get a raw 500 instead of a message naming the bad value.
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> service.registerParent(r));
        assertTrue(e.getMessage().contains("driving"), e.getMessage());
        assertTrue(e.getMessage().contains("teaching_tamil"), e.getMessage());
        verify(userRepository, never()).save(any(SstsUser.class));
    }

    @Test
    void theOfferWithNoAreasIsAllowed() {
        stubHappyPath();
        RegisterRequest r = validRequest();
        r.setWantsToVolunteer(true);
        r.setVolunteerAreas(List.of());

        service.registerParent(r);

        ArgumentCaptor<SstsUser> captor = ArgumentCaptor.forClass(SstsUser.class);
        verify(userRepository).save(captor.capture());
        assertTrue(captor.getValue().isWantsToVolunteer());
        assertNull(captor.getValue().getVolunteerAreas());
    }

    /**
     * The registration form is the only place these values enter from the public
     * side, so the email opt-in must not be able to set the OFFER by itself.
     */
    @Test
    void registeringNeverMarksAParentAsAVolunteerByDefault() {
        stubHappyPath();
        service.registerParent(validRequest());

        ArgumentCaptor<SstsUser> captor = ArgumentCaptor.forClass(SstsUser.class);
        verify(userRepository).save(captor.capture());
        assertFalse(captor.getValue().isWantsToVolunteer());
    }
}
