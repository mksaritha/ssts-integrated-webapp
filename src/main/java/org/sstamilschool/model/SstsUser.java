package org.sstamilschool.model;

import jakarta.persistence.*;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

@Entity
@Table(name = "ssts_users")
public class SstsUser implements UserDetails, Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String username;

    @Column(nullable = false, unique = true, length = 100)
    private String email;

    @Column(nullable = false, length = 255)
    private String passwordHash;

    @Column(nullable = false, length = 100)
    private String fullName;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "role_id", nullable = false)
    private SstsRole role;

    @Column(nullable = false, length = 20)
    private String userType = "parent";

    @Column(length = 100)
    private String designation;

    private LocalDate joiningDate;

    private LocalDate lastDate;

    @Column(nullable = false)
    private boolean receiveNewsletter = true;

    @Column(nullable = false)
    private boolean receiveVolunteerUpdates = true;

    /**
     * A parent asking to VOLUNTEER. Deliberately NOT the same field as
     * {@code receiveVolunteerUpdates}: that one is a marketing opt-in ("email me
     * about volunteering"), this one is an offer of help. They were conflated
     * until the parent volunteer-intake work split them, because a parent eager
     * to help may not want the email, and one who wants the email may not want
     * to help -- collapsing them loses both answers.
     */
    @Column(nullable = false)
    private boolean wantsToVolunteer = false;

    /**
     * Comma-separated volunteering areas, e.g. {@code "teaching_tamil, events"}.
     * A String rather than a join table: the vocabulary is a short FIXED list, so
     * a normalised table would buy nothing but a second entity to maintain. The
     * vocabulary is constrained by {@code chk_ssts_users_volunteer_areas} in
     * sql/schema.sql and re-checked in Java by VolunteerAreas, because a CHECK
     * is invisible to this project's tests (every repository is mocked) and
     * would otherwise surface as a raw 500.
     */
    @Column(columnDefinition = "TEXT")
    private String volunteerAreas;

    @Column(nullable = false)
    private boolean isActive = true;

    @Column(nullable = false)
    private boolean emailVerified = false;

    // Per-person detail (was ssts_user_profiles, merged in)
    private LocalDate dateOfBirth;
    @Column(columnDefinition = "TEXT")
    private String bio;
    @Column(length = 100)
    private String occupation;
    @Column(length = 100)
    private String employer;
    private Integer yearsInCommunity = 0;
    @Column(length = 20)
    private String phone;
    @Column(length = 100)
    private String alternateEmail;
    @Column(length = 255)
    private String addressLine1;
    @Column(length = 255)
    private String addressLine2;
    @Column(length = 100)
    private String city;
    @Column(length = 50)
    private String state;
    @Column(length = 20)
    private String zipCode;
    @Column(length = 50)
    private String country = "USA";
    @Column(length = 500)
    private String avatarUrl;
    @Column(columnDefinition = "TEXT")
    private String priorEducation;
    @Column(columnDefinition = "TEXT")
    private String priorTamilExperience;
    @Column(columnDefinition = "TEXT")
    private String priorTeachingExperience;
    @Column(columnDefinition = "TEXT")
    private String priorVolunteerExperience;
    @Column(columnDefinition = "TEXT")
    private String certifications;
    @Column(columnDefinition = "TEXT")
    private String interests;
    @Column(length = 100)
    private String department;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    private LocalDateTime lastLogin;

    public SstsUser() {
    }

    public SstsUser(String username, String email, String passwordHash, String fullName, SstsRole role) {
        this.username = username;
        this.email = email;
        this.passwordHash = passwordHash;
        this.fullName = fullName;
        this.role = role;
    }

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    // Getters and setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public SstsRole getRole() { return role; }
    public void setRole(SstsRole role) { this.role = role; }

    public String getUserType() { return userType; }
    public void setUserType(String userType) { this.userType = userType; }


    public String getDesignation() { return designation; }
    public void setDesignation(String designation) { this.designation = designation; }

    public LocalDate getJoiningDate() { return joiningDate; }
    public void setJoiningDate(LocalDate joiningDate) { this.joiningDate = joiningDate; }

    public LocalDate getLastDate() { return lastDate; }
    public void setLastDate(LocalDate lastDate) { this.lastDate = lastDate; }

    public boolean isReceiveNewsletter() { return receiveNewsletter; }
    public void setReceiveNewsletter(boolean receiveNewsletter) { this.receiveNewsletter = receiveNewsletter; }

    public boolean isReceiveVolunteerUpdates() { return receiveVolunteerUpdates; }
    public void setReceiveVolunteerUpdates(boolean receiveVolunteerUpdates) { this.receiveVolunteerUpdates = receiveVolunteerUpdates; }

    public boolean isWantsToVolunteer() { return wantsToVolunteer; }
    public void setWantsToVolunteer(boolean wantsToVolunteer) { this.wantsToVolunteer = wantsToVolunteer; }

    public String getVolunteerAreas() { return volunteerAreas; }
    public void setVolunteerAreas(String volunteerAreas) { this.volunteerAreas = volunteerAreas; }

    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }

    public boolean isEmailVerified() { return emailVerified; }
    public void setEmailVerified(boolean emailVerified) { this.emailVerified = emailVerified; }

    public LocalDate getDateOfBirth() { return dateOfBirth; }
    public void setDateOfBirth(LocalDate dateOfBirth) { this.dateOfBirth = dateOfBirth; }
    public String getBio() { return bio; }
    public void setBio(String bio) { this.bio = bio; }
    public String getOccupation() { return occupation; }
    public void setOccupation(String occupation) { this.occupation = occupation; }
    public String getEmployer() { return employer; }
    public void setEmployer(String employer) { this.employer = employer; }
    public Integer getYearsInCommunity() { return yearsInCommunity; }
    public void setYearsInCommunity(Integer yearsInCommunity) { this.yearsInCommunity = yearsInCommunity; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getAlternateEmail() { return alternateEmail; }
    public void setAlternateEmail(String alternateEmail) { this.alternateEmail = alternateEmail; }
    public String getAddressLine1() { return addressLine1; }
    public void setAddressLine1(String addressLine1) { this.addressLine1 = addressLine1; }
    public String getAddressLine2() { return addressLine2; }
    public void setAddressLine2(String addressLine2) { this.addressLine2 = addressLine2; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getState() { return state; }
    public void setState(String state) { this.state = state; }
    public String getZipCode() { return zipCode; }
    public void setZipCode(String zipCode) { this.zipCode = zipCode; }
    public String getCountry() { return country; }
    public void setCountry(String country) { this.country = country; }
    public String getAvatarUrl() { return avatarUrl; }
    public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }
    public String getPriorEducation() { return priorEducation; }
    public void setPriorEducation(String priorEducation) { this.priorEducation = priorEducation; }
    public String getPriorTamilExperience() { return priorTamilExperience; }
    public void setPriorTamilExperience(String priorTamilExperience) { this.priorTamilExperience = priorTamilExperience; }
    public String getPriorTeachingExperience() { return priorTeachingExperience; }
    public void setPriorTeachingExperience(String priorTeachingExperience) { this.priorTeachingExperience = priorTeachingExperience; }
    public String getPriorVolunteerExperience() { return priorVolunteerExperience; }
    public void setPriorVolunteerExperience(String priorVolunteerExperience) { this.priorVolunteerExperience = priorVolunteerExperience; }
    public String getCertifications() { return certifications; }
    public void setCertifications(String certifications) { this.certifications = certifications; }
    public String getInterests() { return interests; }
    public void setInterests(String interests) { this.interests = interests; }
    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }

    public LocalDateTime getLastLogin() { return lastLogin; }
    public void setLastLogin(LocalDateTime lastLogin) { this.lastLogin = lastLogin; }

    @Override
    public Collection<SimpleGrantedAuthority> getAuthorities() {
        return role != null
            ? List.of(new SimpleGrantedAuthority("ROLE_" + role.getName().toUpperCase()))
            : List.of();
    }

    @Override
    public String getPassword() { return passwordHash; }

    @Override
    public boolean isAccountNonExpired() { return true; }

    @Override
    public boolean isAccountNonLocked() { return true; }

    @Override
    public boolean isCredentialsNonExpired() { return true; }

    @Override
    public boolean isEnabled() { return isActive; }
}