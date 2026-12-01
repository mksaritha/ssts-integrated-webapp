package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.sstamilschool.model.SstsClassroom;
import org.sstamilschool.repository.SstsClassroomRepository;

@Service
public class ClassroomService {

    private final SstsClassroomRepository classroomRepository;

    public ClassroomService(SstsClassroomRepository classroomRepository) {
        this.classroomRepository = classroomRepository;
    }

    @Transactional(readOnly = true)
    public List<SstsClassroom> findAll() {
        return classroomRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<SstsClassroom> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return classroomRepository.findById(id);
    }

    @Transactional
    public SstsClassroom save(SstsClassroom classroom) {
        return classroomRepository.save(classroom);
    }

    @Transactional
    public void deleteById(Long id) {
        classroomRepository.deleteById(id);
    }
}
