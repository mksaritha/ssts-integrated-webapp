package org.sstamilschool.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import org.sstamilschool.model.SstsFeatureFlag;

public interface SstsFeatureFlagRepository extends JpaRepository<SstsFeatureFlag, Long> {

    Optional<SstsFeatureFlag> findByModuleKey(String moduleKey);

    /**
     * The URL gate's single read, on the hot path of every /superadmin request.
     *
     * <p>It counts rather than returning {@code boolean} on purpose. A
     * {@code @Query} that selects the ENTITY and returns a primitive
     * {@code boolean} throws at runtime -- "Null return value from advice does
     * not match primitive return type" -- because a query matching no rows
     * yields null and the repository proxy cannot unbox it. COUNT is an
     * aggregate, so it always returns exactly one row and is never null. Do not
     * "simplify" this back to a boolean predicate.
     *
     * <p>It counts enabled AND released rather than just enabled, so a row left
     * in an impossible state by hand-editing the table still fails CLOSED
     * (module hidden) rather than open. The DB CHECK should make that state
     * unreachable; this is the belt to that braces, and it costs nothing.
     */
    @Query("SELECT COUNT(f) FROM SstsFeatureFlag f WHERE f.moduleKey = :moduleKey "
            + "AND f.enabled = true AND f.readiness = 'released'")
    long countReleased(@Param("moduleKey") String moduleKey);

    /** One read for the nav submenu and the /superadmin cards. */
    @Query("SELECT f FROM SstsFeatureFlag f WHERE f.enabled = true AND f.readiness = 'released' ORDER BY f.id")
    List<SstsFeatureFlag> findAllReleased();

    List<SstsFeatureFlag> findAllByOrderByIdAsc();
}
