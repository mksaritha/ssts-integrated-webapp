package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.sstamilschool.model.SstsHonorRollRule;
import org.sstamilschool.repository.SstsHonorRollRuleRepository;

/**
 * Plain CRUD for {@code ssts_honor_roll_rules}.
 *
 * <p>Uncached: this is administrative SIS state read once per page view over a
 * handful of rows, so a cached copy would only risk showing a stale rule.
 */
@Service
public class HonorRollRuleService {

    private final SstsHonorRollRuleRepository honorRollRuleRepository;

    public HonorRollRuleService(SstsHonorRollRuleRepository honorRollRuleRepository) {
        this.honorRollRuleRepository = honorRollRuleRepository;
    }

    @Transactional(readOnly = true)
    public List<SstsHonorRollRule> findAll() {
        return honorRollRuleRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<SstsHonorRollRule> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return honorRollRuleRepository.findById(id);
    }

    @Transactional
    public SstsHonorRollRule save(SstsHonorRollRule honorRollRule) {
        return honorRollRuleRepository.save(honorRollRule);
    }

    @Transactional
    public void deleteById(Long id) {
        honorRollRuleRepository.deleteById(id);
    }
}
