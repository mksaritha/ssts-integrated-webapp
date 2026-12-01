package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.sstamilschool.model.SstsCourse;
import org.sstamilschool.repository.SstsCourseRepository;

/**
 * Plain CRUD for {@code ssts_courses}.
 *
 * <p>Uncached: this is administrative SIS state read once per page view over a
 * handful of rows, so a cached copy would only risk showing a stale course.
 */
@Service
public class CourseService {

    private final SstsCourseRepository courseRepository;

    public CourseService(SstsCourseRepository courseRepository) {
        this.courseRepository = courseRepository;
    }

    @Transactional(readOnly = true)
    public List<SstsCourse> findAll() {
        return courseRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<SstsCourse> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return courseRepository.findById(id);
    }

    @Transactional
    public SstsCourse save(SstsCourse course) {
        return courseRepository.save(course);
    }

    @Transactional
    public void deleteById(Long id) {
        courseRepository.deleteById(id);
    }
}
