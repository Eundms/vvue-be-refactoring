package com.exciting.vvue.cycle;

import static java.time.temporal.ChronoUnit.DAYS;

import com.exciting.vvue.cycle.CycleController.Period;
import com.exciting.vvue.cycle.CycleController.Plan;
import java.util.IntSummaryStatistics;
import java.util.List;

// Owner-only statistics. Six observations and the spread cutoff are display policy,
// not a clinical definition of irregularity or a statistical confidence interval.
record CycleHistory(int cycles, int completed, int interval, int duration,
                    int shortest, int longest) {
  private static final int LIMIT = 6;

  static CycleHistory from(List<Period> records) {
    var gaps = new IntSummaryStatistics();
    var lengths = new IntSummaryStatistics();
    for (int i = records.size() - 1; i >= 0 && i >= records.size() - LIMIT - 1; i--) {
      Period p = records.get(i);
      if (i > 0 && gaps.getCount() < LIMIT)
        gaps.accept(Math.toIntExact(DAYS.between(records.get(i - 1).start(), p.start())));
      if (p.end() != null && lengths.getCount() < LIMIT)
        lengths.accept(Math.toIntExact(DAYS.between(p.start(), p.end()) + 1));
    }
    return new CycleHistory((int) gaps.getCount(), (int) lengths.getCount(),
        (int) Math.round(gaps.getAverage()), (int) Math.round(lengths.getAverage()),
        gaps.getCount() == 0 ? 0 : gaps.getMin(), gaps.getCount() == 0 ? 0 : gaps.getMax());
  }

  @com.fasterxml.jackson.annotation.JsonProperty("variable")
  boolean variable() {
    return cycles > 0 && (longest - shortest > 7 || shortest < 21 || longest > 35);
  }

  Plan apply(Plan baseline, CycleController.Automatic automatic) {
    boolean useGaps = automatic.interval() && cycles > 0;
    int gap = useGaps ? interval : baseline.interval();
    int days = automatic.duration() && completed > 0 ? duration : baseline.duration();
    // An unfinished entry still contributes its start date, never a partial duration.
    if ((useGaps && (shortest < 15 || longest > 365)) || days >= (useGaps ? shortest : gap))
      return new Plan(null, baseline.interval(), baseline.duration(), true);
    return new Plan(baseline.anchor(), gap, days, variable());
  }
}
