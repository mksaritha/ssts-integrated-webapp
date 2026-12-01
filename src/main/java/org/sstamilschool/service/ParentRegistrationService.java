package org.sstamilschool.service;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.sstamilschool.dto.RegisterRequest;
import org.sstamilschool.model.SstsRole;
import org.sstamilschool.model.SstsUser;
import org.sstamilschool.repository.SstsRoleRepository;
import org.sstamilschool.repository.SstsUserRepository;
import org.sstamilschool.util.VolunteerAreas;

/**
 * Parent self-registration.
 *
 * <p>This is the single owner of the parent registration rules. It exists as its
 * own service so the parent module ({@code /parent/register}) and the legacy
 * {@code /register} URL share ONE implementation -- two entry points calling two
 * copies of this logic is exactly the drift this project keeps having to undo.
 *
 * <p>Note what this service does NOT do: it never chooses a role from user input
 * and never sets {@code userType} from the request. Both are fixed here
 * ({@link #PARENT_ROLE_NAME} and {@code "parent"}), so a crafted POST cannot
 * register itself as staff or admin. Staff and admin accounts are created by a
 * super-admin through {@code /superadmin/users} and are deliberately not
 * self-service.
 */
@Service
public class ParentRegistrationService {

    /** Seeded by sql/data.sql. The lowest-privilege role a parent can hold. */
    public static final String PARENT_ROLE_NAME = "read_only";

    /** CHECK (user_type IN ...) in sql/schema.sql. Routing only, never authority. */
    private static final String PARENT_USER_TYPE = "parent";

    private final SstsUserRepository userRepository;
    private final SstsRoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final ParentService parentService;

    public ParentRegistrationService(SstsUserRepository userRepository,
                                     SstsRoleRepository roleRepository,
                                     PasswordEncoder passwordEncoder,
                                     ParentService parentService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.parentService = parentService;
    }

    /**
     * Creates the parent account and its family row in one transaction.
     *
     * @throws IllegalArgumentException if the username or email is taken, the two
     *         passwords differ, or a supplied second parent's email has no name.
     *         Every message is written to be shown to the registering parent.
     */
    @Transactional
    public SstsUser registerParent(RegisterRequest request) {
        if (request.getPassword() == null || !request.getPassword().equals(request.getConfirmPassword())) {
            throw new IllegalArgumentException("Passwords do not match.");
        }
        // chk_ssts_families_parent2_email_needs_name: an email with no name is
        // unusable for a school. A name with no email is fine -- the second
        // parent is simply not recorded. Checked here so the parent sees which
        // field to fix, rather than a raw constraint violation from the INSERT.
        if (!isBlank(request.getParent2Email()) && isBlank(request.getParent2FullName())) {
            throw new IllegalArgumentException(
                    "Please give the second parent's name, or leave their email blank.");
        }

        if (userRepository.existsByUsername(request.getUsername())) {
            throw new IllegalArgumentException("That username is already taken.");
        }
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new IllegalArgumentException("That email is already registered.");
        }

        SstsRole parentRole = roleRepository.findByName(PARENT_ROLE_NAME)
                .orElseThrow(() -> new IllegalStateException(
                        "Default role '" + PARENT_ROLE_NAME + "' is not configured."));

        SstsUser user = new SstsUser();
        user.setUsername(request.getUsername());
        user.setEmail(request.getEmail());
        user.setFullName(request.getFullName());
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        // Fixed here, never taken from the request: a parent must not be able to
        // choose their own role.
        user.setRole(parentRole);
        user.setUserType(PARENT_USER_TYPE);
        user.setActive(true);
        user.setEmailVerified(false);
        user.setReceiveNewsletter(request.isReceiveNewsletter());
        user.setReceiveVolunteerUpdates(request.isReceiveVolunteerUpdates());

        // The user row carries IDENTITY and PERSON facts only. The contact block
        // (phone, address) is deliberately NOT set here: for user_type='parent'
        // that data belongs to the household in ssts_families, and
        // UserAdminService.copyPerPersonFields already refuses to write it on the
        // admin path. Setting it here too is what let the two paths disagree.
        // Everything below is a property of the PERSON, not the household.
        user.setAlternateEmail(request.getAlternateEmail());
        user.setBio(request.getBio());
        user.setOccupation(request.getOccupation());
        user.setEmployer(request.getEmployer());
        user.setYearsInCommunity(request.getYearsInCommunity());
        user.setPriorEducation(request.getPriorEducation());
        user.setPriorTamilExperience(request.getPriorTamilExperience());
        user.setPriorVolunteerExperience(request.getPriorVolunteerExperience());
        user.setInterests(request.getInterests());

        // Volunteering intake. Two rules worth stating, because both are ways the
        // stored value can quietly disagree with what the parent ticked:
        //  1. Ticking areas WITHOUT the "I want to volunteer" box stores no areas.
        //     The areas are a detail of the offer, not a standing interest, so a
        //     stray tick must not create a volunteer lead on its own.
        //  2. normalise() REJECTS an unknown slug by name. Without it the CHECK
        //     constraint chk_ssts_users_volunteer_areas would turn a crafted POST
        //     into a raw 500, which is exactly the failure mode the gallery and
        //     user modules already had to catch.
        user.setWantsToVolunteer(request.isWantsToVolunteer());
        user.setVolunteerAreas(request.isWantsToVolunteer()
                ? VolunteerAreas.normalise(request.getVolunteerAreas())
                : null);

        SstsUser saved;
        try {
            saved = userRepository.save(user);
        } catch (DataIntegrityViolationException e) {
            // The existsBy checks above are a check-then-act race: two parents
            // submitting the same username at the same moment both pass them, and
            // the UNIQUE index is what actually refuses the second. Without this
            // catch that surfaces as a raw 500 instead of the same friendly
            // message the pre-check would have produced.
            if (userRepository.existsByUsername(request.getUsername())) {
                throw new IllegalArgumentException("That username is already taken.");
            }
            if (userRepository.existsByEmail(request.getEmail())) {
                throw new IllegalArgumentException("That email is already registered.");
            }
            throw e;
        }

        // Same transaction: a parent account without a family is the state every
        // previously-registered parent was left in, because nothing created one.
        parentService.createFamilyForNewParent(saved, request);

        return saved;
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
