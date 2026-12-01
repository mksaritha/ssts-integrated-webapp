package org.sstamilschool.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * Pins the volunteering-area vocabulary, and transcribes
 * {@code chk_ssts_users_volunteer_areas} from sql/schema.sql to prove Java and
 * Postgres agree.
 *
 * <p>This test is the ONLY thing standing between the two lists. The database
 * cannot be read from Java, so the slug vocabulary is necessarily stated twice --
 * once in {@link VolunteerAreas} and once in the CHECK -- and nothing else would
 * notice when they drifted. A CHECK is otherwise invisible here, because every
 * repository in every service and controller test is a Mockito mock. This is the
 * same defence {@code DonorPathConstraintTest} gives the donor CHECKs.
 *
 * <p>It is a TRANSCRIPTION of the Postgres regex, not a database test, for the
 * same reason: these tests must stay DB-free.
 */
class VolunteerAreasTest {

    /**
     * Copied verbatim from {@code chk_ssts_users_volunteer_areas} in
     * sql/schema.sql. If the SQL changes, this MUST change with it --
     * {@link #javaAndTheCheckAgreeOnTheVocabulary()} is what makes that
     * obligation enforceable.
     */
    private static final String CHECK_REGEX =
            "^(teaching_tamil|kitchen|events|transport|fundraising|administration)"
          + "(, (teaching_tamil|kitchen|events|transport|fundraising|administration))*$";

    private static final Pattern CHECK = Pattern.compile(CHECK_REGEX);

    private static boolean postgresAccepts(String value) {
        return value != null && CHECK.matcher(value).matches();
    }

    // ------------------------------------------------------- the two lists agree

    @Test
    void javaAndTheCheckAgreeOnTheVocabulary() {
        // Every slug Java offers must be accepted by the transcribed CHECK...
        for (String slug : VolunteerAreas.all()) {
            assertThat(postgresAccepts(slug))
                    .as("schema.sql's CHECK does not accept the slug Java offers: %s", slug)
                    .isTrue();
        }
    }

    @Test
    void theCheckAcceptsNothingJavaDoesNotOffer() {
        // ...and the reverse. Without this, adding a slug to the CHECK alone would
        // let a value in that the form can never produce and Java would strip.
        Pattern alternation = Pattern.compile("\\(([a-z_]+(?:\\|[a-z_]+)+)\\)");
        var m = alternation.matcher(CHECK_REGEX);
        assertThat(m.find()).as("could not read the alternation out of the CHECK").isTrue();

        String[] fromCheck = m.group(1).split("\\|");
        assertThat(List.of(fromCheck))
                .as("the CHECK's vocabulary has drifted from VolunteerAreas.all()")
                .containsExactlyInAnyOrderElementsOf(VolunteerAreas.all());
    }

    @Test
    void theSeparatorMatchesTheCheck() {
        // The CHECK hard-codes ", " between tokens. If SEPARATOR changed without
        // the CHECK changing, every stored value would be refused by the database.
        assertThat(VolunteerAreas.SEPARATOR).isEqualTo(", ");
    }

    // ---------------------------------------------------------- normalise / split

    @Test
    void normaliseJoinsInSubmittedOrderWithCommaSpace() {
        assertThat(VolunteerAreas.normalise(List.of("events", "teaching_tamil")))
                .isEqualTo("events, teaching_tamil");
        assertThat(postgresAccepts(VolunteerAreas.normalise(List.of("events", "teaching_tamil"))))
                .isTrue();
    }

    @Test
    void normaliseDropsBlanksAndDuplicatesAndReturnsNullWhenEmpty() {
        assertThat(VolunteerAreas.normalise(List.of("kitchen", "kitchen"))).isEqualTo("kitchen");
        assertThat(VolunteerAreas.normalise(List.of("", "  "))).isNull();
        assertThat(VolunteerAreas.normalise(List.of())).isNull();
        assertThat(VolunteerAreas.normalise(null)).isNull();
    }

    @Test
    void normaliseRejectsAnUnknownSlugAndNamesTheValidOnes() {
        assertThatThrownBy(() -> VolunteerAreas.normalise(List.of("driving")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("driving")
                // The admin form edits this as free text, so the message has to
                // say what IS allowed or the admin is left guessing.
                .hasMessageContaining("teaching_tamil")
                .hasMessageContaining("administration");
    }

    @Test
    void splitToleratesACommaWithNoSpace() {
        assertThat(VolunteerAreas.split("events,transport")).containsExactly("events", "transport");
        assertThat(VolunteerAreas.split(null)).isEmpty();
        assertThat(VolunteerAreas.split("   ")).isEmpty();
    }

    @Test
    void validateStoredRoundTripsEveryCombinationShape() {
        assertThat(VolunteerAreas.validateStored("teaching_tamil, events"))
                .isEqualTo("teaching_tamil, events");
        assertThat(VolunteerAreas.validateStored("events,teaching_tamil"))
                .isEqualTo("events, teaching_tamil");
        assertThat(VolunteerAreas.validateStored("")).isNull();
        assertThat(VolunteerAreas.validateStored(null)).isNull();
    }

    @Test
    void selectedKeepsAnUnknownValueSoItIsStillShown() {
        // A hand-edited or legacy value must survive being rendered, not be
        // silently dropped on the next save.
        assertThat(VolunteerAreas.selected("events, driving"))
                .containsExactly("events", "driving");
    }

    @Test
    void everySlugHasALabel() {
        for (String slug : VolunteerAreas.all()) {
            assertThat(VolunteerAreas.labelFor(slug))
                    .as("no human label for %s", slug)
                    .isNotBlank()
                    .isNotEqualTo(slug);
        }
        // An unknown slug degrades to itself rather than throwing or returning null,
        // because the template may be asked to render a legacy value.
        assertThat(VolunteerAreas.labelFor("driving")).isEqualTo("driving");
    }

    // ------------------------------------------- the CHECK's accept/reject cases

    @Test
    void theCheckAcceptsEachValidAreaAndEveryPair() {
        for (String slug : VolunteerAreas.all()) {
            assertThat(postgresAccepts(slug)).as(slug).isTrue();
        }
        assertThat(postgresAccepts("teaching_tamil, administration")).isTrue();
        assertThat(postgresAccepts(VolunteerAreas.normalise(VolunteerAreas.all()))).isTrue();
        // The canonical separator form of a pair. VolunteerAreas.SEPARATOR is
        // asserted to equal ", " above, so this is the shape every stored value
        // actually has.
        assertThat(postgresAccepts("events, transport")).isTrue();
    }

    @Test
    void theCheckRejectsTheCasesThatWouldOtherwiseSilentlyStore() {
        // An unknown slug: the case the Java validation exists to turn into a
        // readable flash rather than a 500.
        assertThat(postgresAccepts("driving")).isFalse();
        // Case and separator drift, the two most likely hand-edit mistakes.
        // "events,transport" is rejected ONLY for the missing space -- both slugs
        // are valid, which is why the separator is part of the contract.
        assertThat(postgresAccepts("Events")).isFalse();
        assertThat(postgresAccepts("events,transport")).isFalse();
        // Shape errors.
        assertThat(postgresAccepts("events,")).isFalse();
        assertThat(postgresAccepts(",events")).isFalse();
        assertThat(postgresAccepts("")).isFalse();
        // Injection-shaped input must not slip past the alternation.
        assertThat(postgresAccepts("events') OR 1=1--")).isFalse();
    }
}
