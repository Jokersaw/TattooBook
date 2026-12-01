package ru.tattoobook;
import java.time.*;
class RulesSmoke {
 static int n=0;static void check(boolean b){if(!b)throw new AssertionError("check "+n);n++;}
 public static void main(String[] args){var t=OffsetDateTime.parse("2026-12-15T10:00:00+03:00");check(!Rules.overlaps(t,t.plusHours(1),t.plusHours(1),t.plusHours(2)));check(Rules.overlaps(t,t.plusHours(1),t.plusMinutes(30),t.plusHours(2)));check(Rules.duration(30));check(Rules.duration(480));check(!Rules.duration(0));check(!Rules.duration(45));check(!Rules.duration(510));check(Rules.onGrid(t,ZoneId.of("Europe/Moscow")));check(!Rules.onGrid(t.plusMinutes(10),ZoneId.of("Europe/Moscow")));check(Rules.transition("PENDING","CONFIRM"));check(!Rules.transition("CONFIRMED","CONFIRM"));check(Rules.transition("CONFIRMED","RESCHEDULE"));check(!Rules.transition("CANCELLED","RESCHEDULE"));check(Rules.transition("CONFIRMED","COMPLETE"));check(!Rules.transition("REJECTED","CANCEL"));check(Rules.reminderStatus(t.plusMinutes(1),t).equals("SCHEDULED"));check(Rules.reminderStatus(t,t).equals("SKIPPED"));check(Rules.reminderStatus(t.minusMinutes(1),t).equals("SKIPPED"));System.out.println("Rules smoke: "+n+" checks passed");}
}
