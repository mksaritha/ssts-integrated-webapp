package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.sstamilschool.model.SstsDoctor;
import org.sstamilschool.repository.SstsDoctorRepository;

@Service
public class DoctorService {

    private final SstsDoctorRepository doctorRepository;

    public DoctorService(SstsDoctorRepository doctorRepository) {
        this.doctorRepository = doctorRepository;
    }

    @Transactional(readOnly = true)
    public List<SstsDoctor> findAll() {
        return doctorRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<SstsDoctor> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return doctorRepository.findById(id);
    }

    @Transactional
    public SstsDoctor save(SstsDoctor doctor) {
        return doctorRepository.save(doctor);
    }

    @Transactional
    public void deleteById(Long id) {
        doctorRepository.deleteById(id);
    }
}
