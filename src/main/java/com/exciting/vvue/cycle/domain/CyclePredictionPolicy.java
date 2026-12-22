package com.exciting.vvue.cycle.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class CyclePredictionPolicy {
  private static final int FERTILE_LEAD = 5;
  // Cycle day N-14 is start + N-15 when the first day counts as day one.
  private static final int OVULATION_OFFSET = 15;
  private final LocalDate today;

  public CyclePredictionPolicy(LocalDate today) {
    this.today = today;
  }

  public CyclePrediction personal(CycleState state, CycleHistory history) {
    var plan = state.effective(history);
    var estimates = pastEstimates(state);
    addEstimates(plan, today.withDayOfMonth(1).minusDays(35), estimates);
    return project(state.records(), plan, estimates, CycleSharing.ALL);
  }

  public CyclePrediction shared(CycleState state, Long link) {
    var consent = state.consent(link);
    if (consent == null) return null;
    // Never reconstruct a partner's estimates from unpublished dates.
    var plan = state.published(today);
    var estimates = new ArrayList<LocalDate>();
    if (consent.ovulation() || consent.fertile()) {
      addEstimates(plan, today.withDayOfMonth(1), estimates);
    }
    return project(consent.actual() ? state.records() : null, plan, estimates, consent);
  }

  private List<LocalDate> pastEstimates(CycleState state) {
    var dates = state.records();
    var estimates = new ArrayList<LocalDate>();
    for (int i = 0; i + 1 < dates.size(); i++) {
      var history = CycleHistory.from(dates.subList(0, i + 1));
      var prior = history.plan(dates.get(i).start(), state.settings());
      if (prior.anchor() == null || !prior.supportsEstimate()) continue;
      var estimate = prior.anchor().plusDays(prior.interval() - OVULATION_OFFSET);
      if (estimate.isBefore(dates.get(i + 1).start())) estimates.add(estimate);
    }
    return estimates;
  }

  private void addEstimates(CyclePlan plan, LocalDate first, List<LocalDate> estimates) {
    if (!plan.supportsEstimate() || plan.anchor() == null) return;
    var last = today.plusYears(1);
    for (var period : plan.forecast(first, last.plusDays(OVULATION_OFFSET))) {
      var estimate = period.start().minusDays(OVULATION_OFFSET);
      if (!estimate.isBefore(first) && !estimate.isAfter(last)) estimates.add(estimate);
    }
  }

  private CyclePrediction project(List<CycleRecord> actual, CyclePlan plan,
                                  List<LocalDate> estimates, CycleSharing flags) {
    var ranges = ranges(plan);
    return new CyclePrediction(actual, flags.periods() ? plan.forecast(today) : null,
        flags.ovulation() ? List.copyOf(estimates) : null,
        flags.fertile() ? estimates.stream()
            .map(day -> new CycleRecord(day.minusDays(FERTILE_LEAD), day)).toList() : null,
        flags.periods() ? ranges.starts() : null,
        flags.ovulation() ? ranges.ovulation() : null,
        flags.fertile() ? ranges.fertile() : null);
  }

  private record Ranges(CycleRecord starts, CycleRecord ovulation, CycleRecord fertile) {}

  private Ranges ranges(CyclePlan plan) {
    if (plan.anchor() == null || plan.supportsEstimate()) return new Ranges(null, null, null);
    var early = plan.anchor().plusDays(plan.shortest() == null ? plan.interval() : plan.shortest());
    var late = plan.anchor().plusDays(plan.longest() == null ? plan.interval() : plan.longest());
    var starts = early.isBefore(late) && !late.isBefore(today) ? new CycleRecord(early, late) : null;
    // NHS: typically 10–16 days before the next period. Never extend to the previous cycle.
    var first = early.minusDays(16);
    var last = late.minusDays(10);
    if (first.isBefore(plan.anchor()) || last.isBefore(today.withDayOfMonth(1))) {
      return new Ranges(starts, null, null);
    }
    var from = first.minusDays(FERTILE_LEAD);
    return new Ranges(starts, new CycleRecord(first, last),
        new CycleRecord(from.isBefore(plan.anchor()) ? plan.anchor() : from, last));
  }
}
