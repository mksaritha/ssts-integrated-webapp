package org.sstamilschool.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.sstamilschool.model.SstsUser;
import org.sstamilschool.repository.SstsUserRepository;
import org.sstamilschool.util.VolunteerAreas;

/**
 * A parent's SELF-SERVICE for their own volunteering interest.
 *
 * <p>This exists because the intake was one-directional: a parent could offer to
 * volunteer at registration and then never change their mind, while only a
 * super-admin could edit the answer for them through {@code /superadmin/users}.
 * A parent who volunteers for a season and then cannot make Fridays does not email
 * a super-admin, they just quietly go stale -- and the volunteer list the school
 * works from slowly becomes wrong.
 *
 * <p>Two rules are load-bearing here, and both are duplicated policy with
 * {@link ParentRegistrationService}. That is unavoidable and is exactly why the
 * duplication is called out on both sides:
 *
 * <ol>
 *   <li>The areas are a detail of the OFFER, so they are stored {@code null} unless
 *       {@code wantsToVolunteer} is true. A parent who unticks the offer and leaves
 *       a box ticked must end up with no areas, not orphaned ones.</li>
 *   <li>The vocabulary is validated by {@link VolunteerAreas}, so an unknown slug is
 *       a readable message rather than the bare 500 that
 *       {@code chk_ssts_users_volunteer_areas} would otherwise produce.</li>
 * </ol>
 *
 * <p>The account is identified by its id and NOTHING else. There is deliberately no
 * user id parameter on {@link #updateVolunteering}: a self-service form that accepts
 * a posted id would let a parent rewrite another family's volunteer record, which is
 * the mass-assignment mistake the super-admin screens had to be defended against
 * separately.
 *
 * <p>Uncached, like the rest of the parent module: one row, read once per page view.
 */
@Service
public class ParentVolunteeringService {

    private final SstsUserRepository userRepository;

    public ParentVolunteeringService(SstsUserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /** The parent's own row, for rendering the current answer. */
    @Transactional(readOnly = true)
    public SstsUser findForUser(Long userId) {
        if (userId == null) {
            return null;
        }
        return userRepository.findByIdWithRole(userId).orElse(null);
    }

    /**
     * Records the parent's own volunteering answer.
     *
     * @param userId  the ACCOUNT being changed, taken from the authentication
     *                principal by the caller -- never from a request parameter
     * @param wants   whether the parent wants to volunteer at all
     * @param areas   the ticked area slugs; ignored entirely when {@code wants} is
     *                false, including any unknown value among them
     * @return the saved row
     * @throws IllegalArgumentException when an area is not in the vocabulary
     * @throws IllegalStateException    when the account no longer exists
     */
    @Transactional
    public SstsUser updateVolunteering(Long userId, boolean wants, List<String> areas) {
        SstsUser user = userRepository.findByIdWithRole(userId)
                .orElseThrow(() -> new IllegalStateException("Your account no longer exists."));

        user.setWantsToVolunteer(wants);
        // Rule 1: no offer, no areas. Note the validation is INSIDE the branch, so a
        // crafted POST cannot use an unknown slug to get a validation error while the
        // offer is unticked -- it is simply ignored, which is the same answer the
        // parent would get from unticking the box in the browser.
        user.setVolunteerAreas(wants ? VolunteerAreas.normalise(areas) : null);

        return userRepository.save(user);
    }
}