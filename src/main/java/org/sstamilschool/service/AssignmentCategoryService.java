package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.sstamilschool.model.SstsAssignmentCategory;
import org.sstamilschool.repository.SstsAssignmentCategoryRepository;

/**
 * Plain CRUD for {@code ssts_assignment_categories}.
 *
 * <p>Uncached: this is administrative SIS state read once per page view over a
 * handful of rows, so a cached copy would only risk showing stale categories.
 */
@Service
public class AssignmentCategoryService {

    private final SstsAssignmentCategoryRepository assignmentCategoryRepository;

    public AssignmentCategoryService(SstsAssignmentCategoryRepository assignmentCategoryRepository) {
        this.assignmentCategoryRepository = assignmentCategoryRepository;
    }

    @Transactional(readOnly = true)
    public List<SstsAssignmentCategory> findAll() {
        return assignmentCategoryRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<SstsAssignmentCategory> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return assignmentCategoryRepository.findById(id);
    }

    @Transactional
    public SstsAssignmentCategory save(SstsAssignmentCategory assignmentCategory) {
        return assignmentCategoryRepository.save(assignmentCategory);
    }

    @Transactional
    public void deleteById(Long id) {
        assignmentCategoryRepository.deleteById(id);
    }
}
