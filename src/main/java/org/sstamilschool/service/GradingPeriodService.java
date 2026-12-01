package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.sstamilschool.model.SstsGradingPeriod;
import org.sstamilschool.repository.SstsGradingPeriodRepository;

/**
 * Plain CRUD for {@code ssts_grading_periods}.
 *
 * <p>Uncached: this is administrative SIS state read once per page view over a
 * handful of rows, so a cached copy would only risk showing a stale period.
 */
@Service
public class GradingPeriodService {

    private final SstsGradingPeriodRepository gradingPeriodRepository;

    public GradingPeriodService(SstsGradingPeriodRepository gradingPeriodRepository) {
        this.gradingPeriodRepository = gradingPeriodRepository;
    }

    @Transactional(readOnly = true)
    public List<SstsGradingPeriod> findAll() {
        return gradingPeriodRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<SstsGradingPeriod> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return gradingPeriodRepository.findById(id);
    }

    @Transactional
    public SstsGradingPeriod save(SstsGradingPeriod gradingPeriod) {
        return gradingPeriodRepository.save(gradingPeriod);
    }

    @Transactional
    public void deleteById(Long id) {
        gradingPeriodRepository.deleteById(id);
    }
}
