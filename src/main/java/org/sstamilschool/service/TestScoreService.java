package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.sstamilschool.model.SstsTestScore;
import org.sstamilschool.repository.SstsTestScoreRepository;

/**
 * Plain CRUD for {@code ssts_test_scores}.
 *
 * <p>Uncached, deliberately: a stale score is a correctness problem, not a slow
 * page, so the rows are read live every time.
 */
@Service
public class TestScoreService {

    private final SstsTestScoreRepository testScoreRepository;

    public TestScoreService(SstsTestScoreRepository testScoreRepository) {
        this.testScoreRepository = testScoreRepository;
    }

    @Transactional(readOnly = true)
    public List<SstsTestScore> findAll() {
        return testScoreRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<SstsTestScore> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return testScoreRepository.findById(id);
    }

    @Transactional
    public SstsTestScore save(SstsTestScore testScore) {
        return testScoreRepository.save(testScore);
    }

    @Transactional
    public void deleteById(Long id) {
        testScoreRepository.deleteById(id);
    }
}
