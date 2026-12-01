package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.sstamilschool.model.SstsTruancyRule;
import org.sstamilschool.repository.SstsTruancyRuleRepository;

/**
 * CRUD for the truancy thresholds (age range, unexcused-day count and the
 * window it is measured over).
 *
 * <p>UNCACHED: this is configuration read once per page view, and a stale
 * threshold would silently mis-flag students, which is a correctness problem
 * rather than a slow page.
 *
 * <p>There is no derived total here -- the threshold IS the row, so there is
 * nothing to aggregate and no stored value that could go stale.
 *
 * <p>The four CHECKs (chk_ssts_truancy_rules_min_age, _max_age, _threshold_days,
 * _threshold_period) are the real guarantee, since validate() does not check
 * constraints.
 */
@Service
public class TruancyRuleService {

    private final SstsTruancyRuleRepository repository;

    public TruancyRuleService(SstsTruancyRuleRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<SstsTruancyRule> findAll() {
        return repository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<SstsTruancyRule> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return repository.findById(id);
    }

    @Transactional
    public SstsTruancyRule save(SstsTruancyRule rule) {
        return repository.save(rule);
    }

    @Transactional
    public boolean deleteById(Long id) {
        if (!repository.existsById(id)) {
            return false;
        }
        repository.deleteById(id);
        return true;
    }
}
