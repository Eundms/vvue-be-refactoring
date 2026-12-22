package com.exciting.vvue.cycle.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public record CyclePlan(LocalDate anchor, int interval, int duration, boolean variable,
            Integer shortest, Integer longest) {
  public CyclePlan(LocalDate anchor, int interval, int duration, boolean variable) {
    this(anchor, interval, duration, variable, null, null);
  }
  public CyclePlan(LocalDate anchor, int interval, int duration) {
    this(anchor, interval, duration, false);
  }
  // ASRM calendar method: cycle day 1 is the start date. For a cycle
  // of N days, day N-14 is start + (N-15), not start + (N-14).
  public boolean supportsEstimate() {
    return !variable && interval >= 21 && interval <= 35;
  }
  List<CycleRecord> forecast(LocalDate today) {
    return forecast(today, today.plusYears(1).plusDays(15));
  }
  List<CycleRecord> forecast(LocalDate today, LocalDate through) {
    List<CycleRecord> result = new ArrayList<>();
    if (anchor == null) return result;
    LocalDate start = anchor.plusDays(interval);
    while (start.plusDays(duration-1).isBefore(today)) start = start.plusDays(interval);
    for (; !start.isAfter(through); start = start.plusDays(interval)) {
      result.add(new CycleRecord(start, start.plusDays(duration-1)));
    }
    return result;
  }
}
