package ru.tattoobook;
import java.time.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class RulesTest {
    final OffsetDateTime t=OffsetDateTime.parse("2026-12-15T10:00:00+03:00");
    @Test void adjacentIntervalsAllowed(){assertFalse(Rules.overlaps(t,t.plusHours(1),t.plusHours(1),t.plusHours(2)));}
    @Test void intersectingIntervalsRejected(){assertTrue(Rules.overlaps(t,t.plusHours(1),t.plusMinutes(30),t.plusHours(2)));}
    @Test void durationBounds(){assertTrue(Rules.duration(30));assertTrue(Rules.duration(480));assertFalse(Rules.duration(0));assertFalse(Rules.duration(45));assertFalse(Rules.duration(510));}
    @Test void grid(){assertTrue(Rules.onGrid(t,ZoneId.of("Europe/Moscow")));assertFalse(Rules.onGrid(t.plusMinutes(10),ZoneId.of("Europe/Moscow")));}
    @Test void statusTransitions(){assertTrue(Rules.transition("PENDING","CONFIRM"));assertFalse(Rules.transition("CONFIRMED","CONFIRM"));assertTrue(Rules.transition("CONFIRMED","RESCHEDULE"));assertFalse(Rules.transition("CANCELLED","RESCHEDULE"));assertTrue(Rules.transition("CONFIRMED","COMPLETE"));assertFalse(Rules.transition("REJECTED","CANCEL"));}
    @Test void reminders(){assertEquals("SCHEDULED",Rules.reminderStatus(t.plusMinutes(1),t));assertEquals("SKIPPED",Rules.reminderStatus(t,t));assertEquals("SKIPPED",Rules.reminderStatus(t.minusMinutes(1),t));}
}
