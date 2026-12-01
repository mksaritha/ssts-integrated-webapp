package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.sstamilschool.model.SstsSection;
import org.sstamilschool.repository.SstsSectionRepository;

/**
 * Plain CRUD for {@code ssts_sections}.
 *
 * <p>Uncached: this is administrative SIS state read once per page view over a
 * handful of rows, so a cached copy would only risk showing a stale section.
 */
@Service
public class SectionService {

    private final SstsSectionRepository sectionRepository;

    public SectionService(SstsSectionRepository sectionRepository) {
        this.sectionRepository = sectionRepository;
    }

    @Transactional(readOnly = true)
    public List<SstsSection> findAll() {
        return sectionRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<SstsSection> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return sectionRepository.findById(id);
    }

    @Transactional
    public SstsSection save(SstsSection section) {
        return sectionRepository.save(section);
    }

    @Transactional
    public void deleteById(Long id) {
        sectionRepository.deleteById(id);
    }
}
