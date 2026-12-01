
package org.sstamilschool.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "ssts_grading_scales")
public class SstsGradingScale {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal minA;

    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal minB;

    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal minC;

    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal minD;

    @Column(nullable = false)
    private boolean isWeighted = false;

    @Column(nullable = false)
    private boolean isDefault = false;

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
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public BigDecimal getMinA() { return minA; }
    public void setMinA(BigDecimal minA) { this.minA = minA; }
    public BigDecimal getMinB() { return minB; }
    public void setMinB(BigDecimal minB) { this.minB = minB; }
    public BigDecimal getMinC() { return minC; }
    public void setMinC(BigDecimal minC) { this.minC = minC; }
    public BigDecimal getMinD() { return minD; }
    public void setMinD(BigDecimal minD) { this.minD = minD; }
    public boolean isIsWeighted() { return isWeighted; }
    public void setIsWeighted(boolean isWeighted) { this.isWeighted = isWeighted; }
    public boolean isIsDefault() { return isDefault; }
    public void setIsDefault(boolean isDefault) { this.isDefault = isDefault; }
    public boolean isIsActive() { return isActive; }
    public void setIsActive(boolean isActive) { this.isActive = isActive; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
