package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.sstamilschool.model.SstsLocation;
import org.sstamilschool.repository.SstsLocationRepository;

@Service
public class LocationService {

    private final SstsLocationRepository locationRepository;

    public LocationService(SstsLocationRepository locationRepository) {
        this.locationRepository = locationRepository;
    }

    @Transactional(readOnly = true)
    public List<SstsLocation> findAll() {
        return locationRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<SstsLocation> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return locationRepository.findById(id);
    }

    @Transactional
    public SstsLocation save(SstsLocation location) {
        return locationRepository.save(location);
    }

    @Transactional
    public void deleteById(Long id) {
        locationRepository.deleteById(id);
    }
}
