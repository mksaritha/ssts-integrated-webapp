package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.sstamilschool.model.SstsStudent;
import org.sstamilschool.repository.SstsStudentRepository;

@Service
public class StudentService {

    private final SstsStudentRepository studentRepository;

    public StudentService(SstsStudentRepository studentRepository) {
        this.studentRepository = studentRepository;
    }

    @Transactional(readOnly = true)
    public List<SstsStudent> findAll() {
        return studentRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<SstsStudent> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return studentRepository.findById(id);
    }

    @Transactional
    public SstsStudent save(SstsStudent student) {
        return studentRepository.save(student);
    }

    @Transactional
    public void deleteById(Long id) {
        studentRepository.deleteById(id);
    }
}
