package org.sstamilschool.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/**
 * A per-module release switch for the /superadmin UI.
 *
 * <p>{@code readiness} and {@code isEnabled} are deliberately separate.
 * {@code isEnabled} is what users see: it drives the nav entry, the
 * /superadmin card, and whether the URL resolves at all. {@code readiness}
 * records WHY, so a half-built screen cannot be switched on by accident --
 * {@code chk_ssts_feature_flags_enable_requires_release} refuses
 * {@code is_enabled = true} unless readiness is already 'released'.
 *
 * <p>{@code moduleKey} is the same token as the /superadmin/&lt;key&gt; URL
 * segment, which is what lets {@code FeatureGateInterceptor} gate a module
 * straight from the request path with no per-controller code. That is also why
 * the DB constrains its shape to {@code ^[a-z][a-z0-9_]*$}: it is an identifier
 * and must match a URL segment exactly.
 *
 * <p>There is deliberately NO cache on this. A flag is read on every
 * /superadmin request, but it is one indexed read over a handful of rows, and
 * a stale flag would hide or expose a whole module -- a correctness problem,
 * not a slow page. See AGENTS.md "Caching".
 */
@Entity
@Table(name = "ssts_feature_flags")
public class SstsFeatureFlag {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** URL segment under /superadmin/, e.g. "donors". */
    @Column(name = "module_key", nullable = false, length = 50)
    private String moduleKey;

    @Column(name = "display_name", nullable = false, length = 100)
    private String displayName;

    /**
     * development | ready | released. Not an enum in the DB sense -- a CHECK
     * constraint pins the set so adding a state is an explicit migration.
     */
    @Column(nullable = false, length = 20)
    private String readiness = "development";

    @Column(name = "is_enabled", nullable = false)
    private boolean enabled = false;

    @Column(length = 255)
    private String notes;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onInsert() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getModuleKey() {
        return moduleKey;
    }

    public void setModuleKey(String moduleKey) {
        this.moduleKey = moduleKey;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getReadiness() {
        return readiness;
    }

    public void setReadiness(String readiness) {
        this.readiness = readiness;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
