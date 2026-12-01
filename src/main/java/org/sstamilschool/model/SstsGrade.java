package org.sstamilschool.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "ssts_grades")
public class SstsGrade {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "gradelevel_id", nullable = false)
    private SstsGradeLevel gradeLevel;

    @Column(nullable = false, length = 9)
    private String academicYear;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "classroom_id", nullable = false)
    private SstsClassroom classroom;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "teacher1_id", nullable = false)
    private SstsUser teacher1;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "teacher2_id")
    private SstsUser teacher2;

    @Column(nullable = false)
    private boolean isActive = true;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public SstsGradeLevel getGradeLevel() { return gradeLevel; }
    public void setGradeLevel(SstsGradeLevel gradeLevel) { this.gradeLevel = gradeLevel; }
    public String getAcademicYear() { return academicYear; }
    public void setAcademicYear(String academicYear) { this.academicYear = academicYear; }
    public SstsClassroom getClassroom() { return classroom; }
    public void setClassroom(SstsClassroom classroom) { this.classroom = classroom; }
    public SstsUser getTeacher1() { return teacher1; }
    public void setTeacher1(SstsUser teacher1) { this.teacher1 = teacher1; }
    public SstsUser getTeacher2() { return teacher2; }
    public void setTeacher2(SstsUser teacher2) { this.teacher2 = teacher2; }
    public boolean isIsActive() { return isActive; }
    public void setIsActive(boolean isActive) { this.isActive = isActive; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
