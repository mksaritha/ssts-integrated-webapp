package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.sstamilschool.model.SstsSchedule;
import org.sstamilschool.repository.SstsScheduleRepository;

/**
 * Plain CRUD for {@code ssts_schedules}.
 *
 * <p>Uncached: this is administrative SIS state read once per page view over a
 * handful of rows, so a cached copy would only risk showing a stale period.
 */
@Service
public class ScheduleService {

    private final SstsScheduleRepository scheduleRepository;

    public ScheduleService(SstsScheduleRepository scheduleRepository) {
        this.scheduleRepository = scheduleRepository;
    }

    @Transactional(readOnly = true)
    public List<SstsSchedule> findAll() {
        return scheduleRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<SstsSchedule> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return scheduleRepository.findById(id);
    }

    @Transactional
    public SstsSchedule save(SstsSchedule schedule) {
        return scheduleRepository.save(schedule);
    }

    @Transactional
    public void deleteById(Long id) {
        scheduleRepository.deleteById(id);
    }
}
