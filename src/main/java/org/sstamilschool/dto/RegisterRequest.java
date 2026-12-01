package org.sstamilschool.dto;

import java.util.ArrayList;
import java.util.List;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * The parent self-registration form.
 *
 * <p>This is the PARENT shape of the data, not a generic "user" shape. A parent's
 * phone and address belong to the household and are written to {@code ssts_families}
 * by {@code ParentService}, while the same fields are deliberately refused on the
 * admin path by {@code UserAdminService.copyPerPersonFields} for
 * {@code user_type='parent'}. Staff and admin accounts are never self-registered;
 * they are created by a super-admin through {@code /superadmin/users}.
 *
 * <p>Every {@code @Size(max = ...)} below mirrors a column limit in
 * {@code sql/schema.sql}, and every {@code @Pattern} mirrors a CHECK constraint.
 * The form's {@code maxlength} attributes are client-side only, so a crafted POST
 * arrives without them; without these a violation surfaces as a raw
 * {@code DataIntegrityViolationException} instead of a message a parent can act on.
 */
public class RegisterRequest {

    /**
     * Deliberately lower than {@code UserAdminController.MIN_PASSWORD_LENGTH} (12),
     * which guards privileged accounts an administrator creates. This is public
     * self-service; 12 characters is a realistic barrier for a parent. The upper
     * bound is not arbitrary: BCrypt silently ignores everything past 72 bytes, so
     * a longer password would be accepted here and then behave differently than the
     * user expects.
     */
    public static final int MIN_PASSWORD_LENGTH = 8;
    public static final int MAX_PASSWORD_LENGTH = 72;

    /**
     * Mirrors chk_ssts_families_phones. That CHECK allows up to 25 characters, but
     * the columns are varchar(20), so 20 is the limit that actually holds. The
     * leading {@code ^$} lets an OPTIONAL phone be left blank, because
     * {@code @Pattern} skips null but not the empty string.
     */
    public static final String OPTIONAL_PHONE = "^$|^[0-9+(). -]{7,20}$";

    @NotBlank(message = "Full name is required.")
    @Size(max = 100, message = "Full name must not exceed 100 characters.")
    private String fullName;

    @NotBlank(message = "Username is required.")
    @Size(min = 3, max = 50, message = "Username must be between 3 and 50 characters.")
    @Pattern(regexp = "^[A-Za-z0-9._-]+$",
             message = "Username may only contain letters, numbers, dots, underscores and hyphens.")
    private String username;

    @NotBlank(message = "Email is required.")
    @Email(message = "Please enter a valid email address.")
    @Size(max = 100, message = "Email must not exceed 100 characters.")
    private String email;

    @NotBlank(message = "Password is required.")
    @Size(min = MIN_PASSWORD_LENGTH, max = MAX_PASSWORD_LENGTH,
          message = "Password must be between 8 and 72 characters.")
    private String password;

    @NotBlank(message = "Please confirm your password.")
    private String confirmPassword;

    private boolean receiveNewsletter = false;
    private boolean receiveVolunteerUpdates = false;

    // --- Volunteering ---------------------------------------------------
    // wantsToVolunteer is an OFFER OF HELP and is deliberately NOT
    // receiveVolunteerUpdates, which is only an email opt-in. A parent who wants
    // to help but wants no email has to be able to say exactly that.
    private boolean wantsToVolunteer = false;

    /**
     * Volunteering areas as submitted, one entry per ticked checkbox. A List
     * rather than a single String because a group of same-named checkboxes is
     * what produces this binding, and because it lets {@link
     * org.sstamilschool.util.VolunteerAreas#normalise} reject an unknown slug by
     * NAME in the error message.
     *
     * <p>Not annotated: the per-element vocabulary is checked in
     * ParentRegistrationService via VolunteerAreas, so an invalid value becomes
     * a readable flash instead of a bean-validation field error the form would
     * have to render.
     */
    private List<String> volunteerAreas = new ArrayList<>();

    // --- Family-owned (ssts_families), not user-owned -------------------
    // These were previously written onto ssts_users. See ParentService: a
    // parent's phone and address belong to the household, and UserAdminService
    // already refuses to write them for user_type='parent'.
    @Pattern(regexp = OPTIONAL_PHONE, message = "Phone may only contain digits and + ( ) . - and must be 7 to 20 characters.")
    private String phone;

    @Pattern(regexp = OPTIONAL_PHONE, message = "Second phone may only contain digits and + ( ) . - and must be 7 to 20 characters.")
    private String phone2;

    @Size(max = 100, message = "Second parent's name must not exceed 100 characters.")
    private String parent2FullName;

    @Email(message = "Please enter a valid email address for the second parent.")
    @Size(max = 100, message = "Second parent's email must not exceed 100 characters.")
    private String parent2Email;

    @Pattern(regexp = OPTIONAL_PHONE, message = "Emergency contact may only contain digits and + ( ) . - and must be 7 to 20 characters.")
    private String emergencyContact;

    // --- Person-owned (ssts_users) --------------------------------------
    @Email(message = "Please enter a valid alternate email address.")
    @Size(max = 100, message = "Alternate email must not exceed 100 characters.")
    private String alternateEmail;

    @Size(max = 255, message = "Address line 1 must not exceed 255 characters.")
    private String addressLine1;

    @Size(max = 255, message = "Address line 2 must not exceed 255 characters.")
    private String addressLine2;

    @Size(max = 100, message = "City must not exceed 100 characters.")
    private String city;

    @Size(max = 50, message = "State must not exceed 50 characters.")
    private String state;

    @Size(max = 20, message = "Zip code must not exceed 20 characters.")
    private String zipCode;

    @Size(max = 50, message = "Country must not exceed 50 characters.")
    private String country = "USA";

    /** ssts_users.bio is `text`, so it is unbounded by the schema. */
    private String bio;

    @Size(max = 100, message = "Occupation must not exceed 100 characters.")
    private String occupation;

    @Size(max = 100, message = "Employer must not exceed 100 characters.")
    private String employer;

    @Min(value = 0, message = "Years in community must not be negative.")
    @Max(value = 200, message = "Please enter a realistic number of years.")
    private Integer yearsInCommunity;

    private String priorEducation;
    private String priorTamilExperience;
    private String priorVolunteerExperience;
    private String interests;

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public String getConfirmPassword() { return confirmPassword; }
    public void setConfirmPassword(String confirmPassword) { this.confirmPassword = confirmPassword; }

    public boolean isReceiveNewsletter() { return receiveNewsletter; }
    public void setReceiveNewsletter(boolean receiveNewsletter) { this.receiveNewsletter = receiveNewsletter; }

    public boolean isReceiveVolunteerUpdates() { return receiveVolunteerUpdates; }
    public void setReceiveVolunteerUpdates(boolean receiveVolunteerUpdates) { this.receiveVolunteerUpdates = receiveVolunteerUpdates; }

    public boolean isWantsToVolunteer() { return wantsToVolunteer; }
    public void setWantsToVolunteer(boolean wantsToVolunteer) { this.wantsToVolunteer = wantsToVolunteer; }

    public List<String> getVolunteerAreas() { return volunteerAreas; }
    public void setVolunteerAreas(List<String> volunteerAreas) { this.volunteerAreas = volunteerAreas; }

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

    public String getBio() { return bio; }
    public void setBio(String bio) { this.bio = bio; }

    public String getOccupation() { return occupation; }
    public void setOccupation(String occupation) { this.occupation = occupation; }

    public String getEmployer() { return employer; }
    public void setEmployer(String employer) { this.employer = employer; }

    public Integer getYearsInCommunity() { return yearsInCommunity; }
    public void setYearsInCommunity(Integer yearsInCommunity) { this.yearsInCommunity = yearsInCommunity; }

    public String getPriorEducation() { return priorEducation; }
    public void setPriorEducation(String priorEducation) { this.priorEducation = priorEducation; }

    public String getPriorTamilExperience() { return priorTamilExperience; }
    public void setPriorTamilExperience(String priorTamilExperience) { this.priorTamilExperience = priorTamilExperience; }

    public String getPriorVolunteerExperience() { return priorVolunteerExperience; }
    public void setPriorVolunteerExperience(String priorVolunteerExperience) { this.priorVolunteerExperience = priorVolunteerExperience; }

    public String getInterests() { return interests; }
    public void setInterests(String interests) { this.interests = interests; }

    public String getPhone2() { return phone2; }
    public void setPhone2(String phone2) { this.phone2 = phone2; }

    public String getParent2FullName() { return parent2FullName; }
    public void setParent2FullName(String parent2FullName) { this.parent2FullName = parent2FullName; }

    public String getParent2Email() { return parent2Email; }
    public void setParent2Email(String parent2Email) { this.parent2Email = parent2Email; }

    public String getEmergencyContact() { return emergencyContact; }
    public void setEmergencyContact(String emergencyContact) { this.emergencyContact = emergencyContact; }
}
