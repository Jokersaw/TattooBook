package ru.tattoobook;
import java.time.*;
import java.math.*;
import java.util.*;
final class Rules {
    private Rules() {}
    static boolean overlaps(OffsetDateTime a, OffsetDateTime b, OffsetDateTime c, OffsetDateTime d) { return a.isBefore(d) && b.isAfter(c); }
    static boolean onGrid(OffsetDateTime t, ZoneId zone) { var z=t.atZoneSameInstant(zone); return z.getMinute()%30==0 && z.getSecond()==0 && z.getNano()==0; }
    static boolean duration(int minutes) { return minutes>=30 && minutes<=480 && minutes%30==0; }
    static String reminderStatus(OffsetDateTime send, OffsetDateTime now) { return send.isAfter(now)?"SCHEDULED":"SKIPPED"; }
    static boolean transition(String status, String action) { return switch(action) { case "CONFIRM","REJECT" -> status.equals("PENDING"); case "CANCEL" -> Set.of("PENDING","CONFIRMED").contains(status); case "COMPLETE","RESCHEDULE" -> status.equals("CONFIRMED"); default -> false; }; }
}
