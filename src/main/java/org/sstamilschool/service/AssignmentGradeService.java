package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.sstamilschool.model.SstsAssignmentGrade;
import org.sstamilschool.repository.SstsAssignmentGradeRepository;

/**
 * Plain CRUD for {@code ssts_assignment_grades}.
 *
 * <p>Uncached, deliberately: a stale grade is a correctness problem, not a slow
 * page, so the rows are read live every time.
 */
@Service
public class AssignmentGradeService {

    private final SstsAssignmentGradeRepository assignmentGradeRepository;

    public AssignmentGradeService(SstsAssignmentGradeRepository assignmentGradeRepository) {
        this.assignmentGradeRepository = assignmentGradeRepository;
    }

    @Transactional(readOnly = true)
    public List<SstsAssignmentGrade> findAll() {
        return assignmentGradeRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<SstsAssignmentGrade> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return assignmentGradeRepository.findById(id);
    }

    @Transactional
    public SstsAssignmentGrade save(SstsAssignmentGrade assignmentGrade) {
        return assignmentGradeRepository.save(assignmentGrade);
    }

    @Transactional
    public void deleteById(Long id) {
        assignmentGradeRepository.deleteById(id);
    }
}
