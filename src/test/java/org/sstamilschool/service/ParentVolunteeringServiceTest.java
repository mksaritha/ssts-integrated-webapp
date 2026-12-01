package org.sstamilschool.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import org.sstamilschool.model.SstsUser;
import org.sstamilschool.repository.SstsUserRepository;

/**
 * The parent self-service volunteering service.
 *
 * <p>These duplicate the two rules that {@code ParentRegistrationService} also
 * enforces -- areas gated on the offer, vocabulary validated in Java -- and the
 * duplication is the point of asserting them here too. A rule enforced on only one
 * of the two write paths is exactly how the two drift apart.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ParentVolunteeringServiceTest {

    @Mock SstsUserRepository userRepository;

    @InjectMocks ParentVolunteeringService service;

    private SstsUser existing(long id) {
        SstsUser u = new SstsUser();
        u.setId(id);
        u.setFullName("Meena Kumaran");
        u.setUserType("parent");
        return u;
    }

    @Test
    void aParentCanOptInToVolunteering() {
        when(userRepository.findByIdWithRole(7L)).thenReturn(Optional.of(existing(7L)));
        when(userRepository.save(any(SstsUser.class))).thenAnswer(i -> i.getArgument(0));

        service.updateVolunteering(7L, true, List.of("teaching_tamil", "events"));

        ArgumentCaptor<SstsUser> captor = ArgumentCaptor.forClass(SstsUser.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().isWantsToVolunteer()).isTrue();
        assertThat(captor.getValue().getVolunteerAreas()).isEqualTo("teaching_tamil, events");
    }

    @Test
    void aParentCanOptOutAndTheAreasAreCleared() {
        SstsUser user = existing(7L);
        user.setWantsToVolunteer(true);
        user.setVolunteerAreas("kitchen, transport");
        when(userRepository.findByIdWithRole(7L)).thenReturn(Optional.of(user));
        when(userRepository.save(any(SstsUser.class))).thenAnswer(i -> i.getArgument(0));

        service.updateVolunteering(7L, false, List.of());

        ArgumentCaptor<SstsUser> captor = ArgumentCaptor.forClass(SstsUser.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().isWantsToVolunteer()).isFalse();
        // Not left orphaned: unticking the offer must remove the areas, or the
        // school keeps a stale volunteer list for someone who withdrew.
        assertThat(captor.getValue().getVolunteerAreas()).isNull();
    }

    /**
     * The gating rule has to hold on this path too. A crafted POST that leaves a
     * ticked box while unticking the offer must store nothing.
     */
    @Test
    void areasWithoutTheOfferAreIgnoredRatherThanStored() {
        when(userRepository.findByIdWithRole(7L)).thenReturn(Optional.of(existing(7L)));
        when(userRepository.save(any(SstsUser.class))).thenAnswer(i -> i.getArgument(0));

        service.updateVolunteering(7L, false, List.of("kitchen", "transport"));

        ArgumentCaptor<SstsUser> captor = ArgumentCaptor.forClass(SstsUser.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().getVolunteerAreas()).isNull();
    }

    /**
     * An unknown area is refused BY NAME. Without this the value reaches the INSERT
     * and chk_ssts_users_volunteer_areas turns it into a bare 500 -- this is the
     * parent's own page, so a 500 is the worst possible answer.
     */
    @Test
    void anUnknownAreaIsRefusedByName() {
        when(userRepository.findByIdWithRole(7L)).thenReturn(Optional.of(existing(7L)));

        assertThatThrownBy(() -> service.updateVolunteering(7L, true, List.of("driving")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("driving")
                .hasMessageContaining("teaching_tamil");

        verify(userRepository, never()).save(any(SstsUser.class));
    }

    /**
     * Validation sits INSIDE the offer branch, so a bad slug is simply ignored when
     * the offer is off -- the same answer as unticking the box in the browser, and
     * not an error page a parent cannot act on.
     */
    @Test
    void anUnknownAreaIsNotEvenValidatedWhenTheOfferIsOff() {
        when(userRepository.findByIdWithRole(7L)).thenReturn(Optional.of(existing(7L)));
        when(userRepository.save(any(SstsUser.class))).thenAnswer(i -> i.getArgument(0));

        service.updateVolunteering(7L, false, List.of("driving"));

        ArgumentCaptor<SstsUser> captor = ArgumentCaptor.forClass(SstsUser.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().getVolunteerAreas()).isNull();
    }

    /** The offer alone is a complete answer; areas are optional. */
    @Test
    void optingInWithNoAreasIsAllowed() {
        when(userRepository.findByIdWithRole(7L)).thenReturn(Optional.of(existing(7L)));
        when(userRepository.save(any(SstsUser.class))).thenAnswer(i -> i.getArgument(0));

        service.updateVolunteering(7L, true, List.of());

        ArgumentCaptor<SstsUser> captor = ArgumentCaptor.forClass(SstsUser.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().isWantsToVolunteer()).isTrue();
        assertThat(captor.getValue().getVolunteerAreas()).isNull();
    }

    @Test
    void aMissingAccountIsRejectedRatherThanSilentlyIgnored() {
        when(userRepository.findByIdWithRole(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateVolunteering(404L, true, List.of("events")))
                .isInstanceOf(IllegalStateException.class);
        verify(userRepository, never()).save(any(SstsUser.class));
    }

    @Test
    void findForUserReturnsNullForAnUnknownAccount() {
        when(userRepository.findByIdWithRole(404L)).thenReturn(Optional.empty());
        assertThat(service.findForUser(404L)).isNull();
        // and must not query at all for a null id
        assertThat(service.findForUser(null)).isNull();
    }

    /**
     * The load-bearing security property: the row changed is the one whose id was
     * passed, and it is read exactly once. Written as times(1) rather than a
     * never(any()) companion, because any() also matches 7L and would contradict
     * the positive verification.
     */
    @Test
    void onlyTheNamedAccountIsEverReadOrWritten() {
        when(userRepository.findByIdWithRole(7L)).thenReturn(Optional.of(existing(7L)));
        when(userRepository.save(any(SstsUser.class))).thenAnswer(i -> i.getArgument(0));

        service.updateVolunteering(7L, true, List.of("events"));

        verify(userRepository, org.mockito.Mockito.times(1)).findByIdWithRole(7L);
        verify(userRepository, org.mockito.Mockito.times(1)).save(any(SstsUser.class));
    }
}