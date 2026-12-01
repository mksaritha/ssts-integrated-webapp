package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.sstamilschool.model.SstsAssignment;
import org.sstamilschool.repository.SstsAssignmentRepository;

/**
 * Plain CRUD for {@code ssts_assignments}.
 *
 * <p>Uncached: this is administrative SIS state edited one row at a time, so a
 * cached list would only risk showing a stale assignment.
 */
@Service
public class AssignmentService {

    private final SstsAssignmentRepository assignmentRepository;

    public AssignmentService(SstsAssignmentRepository assignmentRepository) {
        this.assignmentRepository = assignmentRepository;
    }

    @Transactional(readOnly = true)
    public List<SstsAssignment> findAll() {
        return assignmentRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<SstsAssignment> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return assignmentRepository.findById(id);
    }

    @Transactional
    public SstsAssignment save(SstsAssignment assignment) {
        return assignmentRepository.save(assignment);
    }

    @Transactional
    public void deleteById(Long id) {
        assignmentRepository.deleteById(id);
    }
}
