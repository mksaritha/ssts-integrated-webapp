package org.sstamilschool.service;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.sstamilschool.model.SstsFeatureFlag;
import org.sstamilschool.repository.SstsFeatureFlagRepository;

/**
 * Answers "which /superadmin modules are released?" for the three places that
 * need it: the URL gate ({@code FeatureGateInterceptor}), the nav submenu and
 * the /superadmin cards (both via CommonModelAdvice).
 *
 * <p>UNCACHED on purpose. A flag is one indexed read over a handful of rows, and
 * the alternative is a TTL during which an admin who has just released a module
 * still cannot reach it -- and, worse, a window in which a withdrawn module is
 * still reachable. Agreed cost of an uncached flag is one query per page view.
 *
 * <p>The same three call sites must not disagree, which is why they all ask
 * this service rather than querying the repository themselves.
 */
@Service
@Transactional(readOnly = true)
public class FeatureFlagService {

    private final SstsFeatureFlagRepository repository;

    public FeatureFlagService(SstsFeatureFlagRepository repository) {
        this.repository = repository;
    }

    /**
     * True only when the module is enabled AND released. Fails closed: an
     * unknown key is simply not released, so a module that has no seed row is
     * hidden rather than accidentally open.
     */
    public boolean isReleased(String moduleKey) {
        return moduleKey != null && repository.countReleased(moduleKey) > 0;
    }

    /** Released module keys, in seed order. Drives both nav and cards. */
    public Set<String> releasedModuleKeys() {
        return repository.findAllReleased().stream()
                .map(SstsFeatureFlag::getModuleKey)
                .collect(Collectors.toUnmodifiableSet());
    }

    public List<SstsFeatureFlag> findAll() {
        return repository.findAllByOrderByIdAsc();
    }
}
