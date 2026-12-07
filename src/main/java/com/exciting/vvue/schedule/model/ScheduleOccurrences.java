package com.exciting.vvue.schedule.model;

import java.time.LocalDate;
import java.util.Optional;
import net.fortuna.ical4j.model.Recur;

public final class ScheduleOccurrences {
  private ScheduleOccurrences() {}

  public static Optional<LocalDate> nextOnOrAfter(Schedule schedule, LocalDate date) {
    LocalDate next = null;
    for (ScheduleRule rule : schedule.getRules()) {
      var candidate = nextByRule(rule, date);
      if (candidate != null && (rule.effectiveUntil() == null || !candidate.isAfter(rule.effectiveUntil()))
          && (next == null || candidate.isBefore(next))) next = candidate;
    }
    if (schedule.getRepeatCycle() == RepeatCycle.NONREPEAT && !schedule.getScheduleDate().isBefore(date)) {
      var single = schedule.visitOn(schedule.getScheduleDate());
      if ((single == null || single.getStatus() == ScheduleOccurrence.Status.ACTIVE)
          && (next == null || schedule.getScheduleDate().isBefore(next))) next = schedule.getScheduleDate();
    }
    for (var visit : schedule.getOccurrences().values()) {
      var day = visit.getVisitDate();
      if (visit.getStatus() == ScheduleOccurrence.Status.ACTIVE && !day.isBefore(date)
          && (next == null || day.isBefore(next))) next = day;
    }
    return Optional.ofNullable(next)
        .filter(day -> schedule.getRepeatThrough() == null || !day.isAfter(schedule.getRepeatThrough()));
  }

  private static LocalDate nextByRule(ScheduleRule rule, LocalDate date) {
    LocalDate start = rule.effectiveFrom();
    if (!date.isAfter(start)) return start;
    String frequency = switch (rule.frequency()) {
      case MONTHLY -> "FREQ=MONTHLY";
      case YEARLY -> "FREQ=YEARLY;BYMONTH=" + start.getMonthValue();
      default -> throw new IllegalArgumentException("Unsupported repeat cycle");
    };
    Recur<LocalDate> recurrence = new Recur<>(frequency + ";BYMONTHDAY=" + start.getDayOfMonth());
    return recurrence.getNextDate(start, date.minusDays(1));
  }

  public static boolean occursOn(Schedule schedule, LocalDate date) {
    return nextOnOrAfter(schedule, date).filter(date::equals).isPresent();
  }
}
