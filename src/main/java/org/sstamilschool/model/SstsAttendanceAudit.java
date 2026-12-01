
package org.sstamilschool.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "ssts_attendance_audit")
public class SstsAttendanceAudit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "entry_id", nullable = false)
    private SstsAttendanceEntry entry;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "old_status_id")
    private SstsAttendanceStatus oldStatus;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "new_status_id", nullable = false)
    private SstsAttendanceStatus newStatus;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "changed_by", nullable = false)
    private SstsUser changedBy;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String changeReason;

    @Column(nullable = false)
    private LocalDateTime changedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public SstsAttendanceEntry getEntry() { return entry; }
    public void setEntry(SstsAttendanceEntry entry) { this.entry = entry; }
    public SstsAttendanceStatus getOldStatus() { return oldStatus; }
    public void setOldStatus(SstsAttendanceStatus oldStatus) { this.oldStatus = oldStatus; }
    public SstsAttendanceStatus getNewStatus() { return newStatus; }
    public void setNewStatus(SstsAttendanceStatus newStatus) { this.newStatus = newStatus; }
    public SstsUser getChangedBy() { return changedBy; }
    public void setChangedBy(SstsUser changedBy) { this.changedBy = changedBy; }
    public String getChangeReason() { return changeReason; }
    public void setChangeReason(String changeReason) { this.changeReason = changeReason; }
    public LocalDateTime getChangedAt() { return changedAt; }
    public void setChangedAt(LocalDateTime changedAt) { this.changedAt = changedAt; }
}
