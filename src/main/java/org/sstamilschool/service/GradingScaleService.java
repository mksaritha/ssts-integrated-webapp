package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.sstamilschool.model.SstsGradingScale;
import org.sstamilschool.repository.SstsGradingScaleRepository;

/**
 * Plain CRUD for {@code ssts_grading_scales}.
 *
 * <p>Uncached: this is administrative SIS state read once per page view over a
 * handful of rows, so a cached copy would only risk showing a stale scale.
 */
@Service
public class GradingScaleService {

    private final SstsGradingScaleRepository gradingScaleRepository;

    public GradingScaleService(SstsGradingScaleRepository gradingScaleRepository) {
        this.gradingScaleRepository = gradingScaleRepository;
    }

    @Transactional(readOnly = true)
    public List<SstsGradingScale> findAll() {
        return gradingScaleRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<SstsGradingScale> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return gradingScaleRepository.findById(id);
    }

    @Transactional
    public SstsGradingScale save(SstsGradingScale gradingScale) {
        return gradingScaleRepository.save(gradingScale);
    }

    @Transactional
    public void deleteById(Long id) {
        gradingScaleRepository.deleteById(id);
    }
}
