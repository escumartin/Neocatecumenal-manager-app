package io.github.escumartin.neocatecumenal.agenda.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

class EventScheduleTest {

    private static final LocalDate SATURDAY = LocalDate.of(2030, 5, 18);
    private static final LocalDate SUNDAY = LocalDate.of(2030, 5, 19);
    private static final TimeSlot SLOT = new TimeSlot(LocalTime.of(19, 0), LocalTime.of(20, 30));

    @Test
    void aSingleDayStartsAndEndsWithItsSlot() {
        EventSchedule schedule = new EventSchedule.SingleDay(SATURDAY, SLOT);

        assertThat(schedule.start()).isEqualTo(LocalDateTime.of(2030, 5, 18, 19, 0));
        assertThat(schedule.end()).isEqualTo(LocalDateTime.of(2030, 5, 18, 20, 30));
        assertThat(schedule.firstDate()).isEqualTo(SATURDAY);
        assertThat(schedule.lastDate()).isEqualTo(SATURDAY);
    }

    @Test
    void fullDaysStartAtMidnightAndEndWithTheEndOfTheLastDay() {
        EventSchedule schedule = new EventSchedule.FullDays(SATURDAY, SUNDAY);

        assertThat(schedule.start()).isEqualTo(LocalDateTime.of(2030, 5, 18, 0, 0));
        assertThat(schedule.end()).isEqualTo(LocalDateTime.of(2030, 5, 20, 0, 0));
        assertThat(schedule.firstDate()).isEqualTo(SATURDAY);
        assertThat(schedule.lastDate()).isEqualTo(SUNDAY);
    }

    @Test
    void fullDaysRefuseAnEndDateThatIsNotAfterTheStartDate() {
        assertThatThrownBy(() -> new EventSchedule.FullDays(SATURDAY, SATURDAY))
                .isInstanceOfSatisfying(AgendaFieldInvalid.class, failure -> {
                    assertThat(failure.field()).isEqualTo("endDate");
                    assertThat(failure.code()).isEqualTo("END_NOT_AFTER_START");
                });
        assertThatThrownBy(() -> new EventSchedule.FullDays(SUNDAY, SATURDAY))
                .isInstanceOfSatisfying(AgendaFieldInvalid.class,
                        failure -> assertThat(failure.code()).isEqualTo("END_NOT_AFTER_START"));
    }

    @Test
    void aSingleDayRefusesANullSlot() {
        assertThatThrownBy(() -> new EventSchedule.SingleDay(SATURDAY, null))
                .isInstanceOf(NullPointerException.class);
    }
}
