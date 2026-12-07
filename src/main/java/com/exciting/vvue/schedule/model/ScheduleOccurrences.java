package com.exciting.vvue.schedule.model;

import java.time.LocalDate;
import java.util.Optional;
import net.fortuna.ical4j.model.Recur;

public final class ScheduleOccurrences {
  private ScheduleOccurrences() {}

  public static Optional<LocalDate> nextOnOrAfter(Schedule schedule, LocalDate date) {
    if (schedule.getRepeatCycle() == RepeatCycle.NONREPEAT) {
      var visit = schedule.visitOn(schedule.getScheduleDate());
      if (visit != null && visit.getStatus() == ScheduleOccurrence.Status.CANCELLED) return Optional.empty();
    }
    return nextByRule(schedule, date)
        .filter(next -> schedule.getRepeatThrough() == null || !next.isAfter(schedule.getRepeatThrough()));
  }

  private static Optional<LocalDate> nextByRule(Schedule schedule, LocalDate date) {
    LocalDate start = schedule.getScheduleDate();
    if (!date.isAfter(start)) return Optional.of(start);
    if (schedule.getRepeatCycle() == RepeatCycle.NONREPEAT) return Optional.empty();

    String frequency = switch (schedule.getRepeatCycle()) {
      case MONTHLY -> "FREQ=MONTHLY";
      case YEARLY -> "FREQ=YEARLY;BYMONTH=" + start.getMonthValue();
      default -> throw new IllegalArgumentException("Unsupported repeat cycle");
    };
    Recur<LocalDate> rule = new Recur<>(frequency + ";BYMONTHDAY=" + start.getDayOfMonth());
    return Optional.ofNullable(rule.getNextDate(start, date.minusDays(1)));
  }

  public static boolean occursOn(Schedule schedule, LocalDate date) {
    return nextOnOrAfter(schedule, date).filter(date::equals).isPresent();
  }
}
