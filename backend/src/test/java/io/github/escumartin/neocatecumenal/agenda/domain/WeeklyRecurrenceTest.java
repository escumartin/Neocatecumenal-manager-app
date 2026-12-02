package io.github.escumartin.neocatecumenal.agenda.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class WeeklyRecurrenceTest {

    private static final LocalDate FIRST = LocalDate.of(2032, 1, 12);

    private static void assertInvalid(Runnable action, String field, String code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(AgendaFieldInvalid.class, failure -> {
            assertThat(failure.field()).isEqualTo(field);
            assertThat(failure.code()).isEqualTo(code);
        });
    }

    @Test
    void theDatesRepeatEveryWeekFromTheFirstDateUpToAndIncludingTheUntilDate() {
        WeeklyRecurrence recurrence = new WeeklyRecurrence(FIRST.plusWeeks(7));

        assertThat(recurrence.dates(FIRST)).hasSize(8).startsWith(FIRST).endsWith(FIRST.plusWeeks(7));
    }

    @Test
    void anUntilDateBetweenTwoWeeksExcludesTheIncompleteWeek() {
        WeeklyRecurrence recurrence = new WeeklyRecurrence(FIRST.plusWeeks(2).plusDays(6));

        assertThat(recurrence.dates(FIRST)).containsExactly(FIRST, FIRST.plusWeeks(1), FIRST.plusWeeks(2));
    }

    @Test
    void anUntilDateEqualToTheFirstDateGivesASingleOccurrence() {
        assertThat(new WeeklyRecurrence(FIRST).dates(FIRST)).containsExactly(FIRST);
    }

    @Test
    void anUntilDateBeforeTheFirstDateIsRejected() {
        assertInvalid(() -> new WeeklyRecurrence(FIRST.minusDays(1)).dates(FIRST), "recurrence.until",
                "RECURRENCE_UNTIL_BEFORE_DATE");
    }

    @Test
    void anUntilDateExactlyOneYearAfterGivesFiftyThreeOccurrences() {
        assertThat(new WeeklyRecurrence(FIRST.plusYears(1)).dates(FIRST)).hasSize(53);
    }

    @Test
    void anUntilDateMoreThanOneYearAfterIsRejected() {
        assertInvalid(() -> new WeeklyRecurrence(FIRST.plusYears(1).plusDays(1)).dates(FIRST), "recurrence.until",
                "RECURRENCE_TOO_LONG");
    }

    @Test
    void aMissingUntilDateIsRequired() {
        assertInvalid(() -> new WeeklyRecurrence(null), "recurrence.until", "REQUIRED");
    }
}
