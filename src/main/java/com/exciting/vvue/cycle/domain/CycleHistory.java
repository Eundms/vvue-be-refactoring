package com.exciting.vvue.cycle.domain;

import static java.time.temporal.ChronoUnit.DAYS;

import java.time.LocalDate;
import java.util.IntSummaryStatistics;
import java.util.List;

// The last observed gap and last completed bleed drive the point forecast.
// The recent spread is a display heuristic, not a clinical confidence interval.
public record CycleHistory(int cycles, int completed, int interval, int duration,
                    int shortest, int longest) {
  private static final int LIMIT = 6;

  public static CycleHistory from(List<CycleRecord> records) {
    var gaps = new IntSummaryStatistics();
    int lastGap = 0, lastDuration = 0, completed = 0;
    for (int i = records.size() - 1; i >= 0 && i >= records.size() - LIMIT - 1; i--) {
      CycleRecord p = records.get(i);
      if (i > 0 && gaps.getCount() < LIMIT) {
        int gap = Math.toIntExact(DAYS.between(records.get(i - 1).start(), p.start()));
        if (i == records.size() - 1) lastGap = gap;
        if (gap >= 15 && gap <= 365) gaps.accept(gap);
      }
      if (p.end() != null && completed < LIMIT) {
        if (completed == 0) lastDuration = Math.toIntExact(DAYS.between(p.start(), p.end()) + 1);
        completed++;
      }
    }
    return new CycleHistory((int) gaps.getCount(), completed, lastGap, lastDuration,
        gaps.getCount() == 0 ? 0 : gaps.getMin(), gaps.getCount() == 0 ? 0 : gaps.getMax());
  }

  @com.fasterxml.jackson.annotation.JsonProperty("variable")
  public boolean variable() {
    return cycles > 0 && (longest - shortest > 7 || shortest < 21 || longest > 35);
  }

  public CyclePlan plan(LocalDate anchor, CycleSettings baseline) {
    var automatic = baseline.automatic();
    boolean useGaps = automatic.interval() && interval > 0;
    int gap = useGaps ? interval : baseline.interval();
    int days = automatic.duration() && completed > 0 ? duration : baseline.duration();
    if (gap < 15 || gap > 365 || days >= gap)
      return new CyclePlan(null, baseline.interval(), baseline.duration(), true);
    if (useGaps && variable() && shortest < longest)
      return new CyclePlan(anchor, gap, days, true, shortest, longest);
    return new CyclePlan(anchor, gap, days, variable());
  }
}
