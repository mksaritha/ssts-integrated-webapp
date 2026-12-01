package org.sstamilschool.util;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The volunteering-area vocabulary, in ONE place.
 *
 * <p>Three things have to agree on this list and cannot share a single source at
 * runtime: the {@code <select>} in the parent registration form, the Java
 * validation, and the {@code chk_ssts_users_volunteer_areas} CHECK in
 * sql/schema.sql. The database cannot be read from Java, so the slug list is
 * restated here, and {@code VolunteerAreasVocabularyTest} transcribes the
 * Postgres regex to prove the two agree. That is the same defence
 * {@code DonorPathConstraintTest} gives the donor CHECKs, and for the same
 * reason: a CHECK is invisible to this project's tests, because every
 * repository in every service and controller test is a Mockito mock.
 *
 * <p>Storage is a comma-separated String rather than a join table. The vocabulary
 * is six fixed values, so normalising them into rows would add a second entity,
 * a repository and a migration to store data that is never queried by
 * relationship -- the only question ever asked of it is "which areas did this
 * parent pick", and that is answered by splitting the string.
 *
 * <p>Storage uses {@code ", "} (comma-space) as the separator, matching
 * {@code ParentService.composeStreet}'s choice for the address block, so the
 * column reads as prose when an admin edits it by hand.
 */
public final class VolunteerAreas {

    /** Slug to human label, in the order they are offered on the form. */
    private static final Map<String, String> LABELS = new LinkedHashMap<>();

    static {
        LABELS.put("teaching_tamil", "Teaching Tamil");
        LABELS.put("kitchen", "Kitchen & food service");
        LABELS.put("events", "Events & decorations");
        LABELS.put("transport", "Transport & driving");
        LABELS.put("fundraising", "Fundraising");
        LABELS.put("administration", "Admin & office");
    }

    /** The storage separator. Must match the {@code ", "} in the CHECK regex. */
    public static final String SEPARATOR = ", ";

    private VolunteerAreas() {
    }

    /** Slugs in form order. Never mutate the returned list. */
    public static List<String> all() {
        return List.copyOf(LABELS.keySet());
    }

    /** The full label map, for a Thymeleaf {@code th:each} over a form. */
    public static Map<String, String> labels() {
        return Map.copyOf(LABELS);
    }

    /** Ordered entries, which is what the template actually iterates. */
    public static List<Map.Entry<String, String>> entries() {
        return List.copyOf(LABELS.entrySet());
    }

    public static boolean isKnown(String slug) {
        return LABELS.containsKey(slug);
    }

    /** Human label for a slug, or the slug itself if it is not recognised. */
    public static String labelFor(String slug) {
        return LABELS.getOrDefault(slug, slug);
    }

    /**
     * Validate and canonicalise a submitted list of slugs into the stored form.
     *
     * <p>Order is preserved as submitted rather than sorted, so the value an
     * admin reads back matches the order the parent ticked the boxes. Blank and
     * null entries are dropped, because an unticked checkbox contributes
     * nothing and a hand-edited form leaves trailing separators.
     *
     * @throws IllegalArgumentException naming the offending value, so the
     *         controller can turn it into a flash rather than a 500
     */
    public static String normalise(List<String> slugs) {
        if (slugs == null || slugs.isEmpty()) {
            return null;
        }
        Set<String> chosen = new LinkedHashSet<>();
        for (String raw : slugs) {
            if (raw == null) {
                continue;
            }
            String slug = raw.trim();
            if (slug.isEmpty()) {
                continue;
            }
            if (!isKnown(slug)) {
                // The allowed list is part of the message on purpose: the admin
                // screen edits this as free text, and "not a volunteering area we
                // offer" alone would leave the admin guessing.
                throw new IllegalArgumentException(
                        "\"" + slug + "\" is not a volunteering area we offer. Choose from: "
                                + String.join(", ", LABELS.keySet()) + ".");
            }
            chosen.add(slug);
        }
        return chosen.isEmpty() ? null : String.join(SEPARATOR, chosen);
    }

    /**
     * Validate a comma-separated value typed by an admin into the users form.
     * Mirrors {@link #normalise} so the admin screen cannot store a value the
     * registration screen would have refused.
     */
    public static String validateStored(String stored) {
        if (stored == null || stored.isBlank()) {
            return null;
        }
        return normalise(split(stored));
    }

    /** Split a stored value into slugs, tolerating a comma with no space. */
    public static List<String> split(String stored) {
        if (stored == null || stored.isBlank()) {
            return List.of();
        }
        return List.of(stored.split("\\s*,\\s*"));
    }

    /**
     * The slugs present in a stored value, for pre-checking the form's boxes.
     * Unknown values are kept so a legacy or hand-edited value is still SHOWN
     * rather than silently dropped on the next save.
     */
    public static Set<String> selected(String stored) {
        return new LinkedHashSet<>(split(stored));
    }
}
