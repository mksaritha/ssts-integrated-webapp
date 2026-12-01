package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.sstamilschool.model.SstsAttendanceEntry;
import org.sstamilschool.repository.SstsAttendanceEntryRepository;

class AttendanceServiceEntryTest {

    private final SstsAttendanceEntryRepository entryRepository = mock(SstsAttendanceEntryRepository.class);
    private final AttendanceService service = new AttendanceService(
            mock(org.sstamilschool.repository.SstsAttendanceSessionRepository.class),
            entryRepository,
            mock(org.sstamilschool.repository.SstsAttendanceAuditRepository.class));

    @Test
    void findAllEntries() {
        service.findAllEntries();
        verify(entryRepository).findAll();
    }

    @Test
    void findEntryById() {
        service.findEntryById(1L);
        verify(entryRepository).findById(1L);
    }

    @Test
    void findEntryByIdNull() {
        assertThat(service.findEntryById(null)).isEmpty();
    }

    @Test
    void saveEntry() {
        SstsAttendanceEntry entry = new SstsAttendanceEntry();
        service.saveEntry(entry);
        verify(entryRepository).save(entry);
    }

    @Test
    void deleteEntryById() {
        when(entryRepository.existsById(1L)).thenReturn(true);
        service.deleteEntryById(1L);
        verify(entryRepository).deleteById(1L);
    }
}
