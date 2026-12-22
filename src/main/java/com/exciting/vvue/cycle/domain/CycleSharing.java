package com.exciting.vvue.cycle.domain;

import java.time.LocalDate;

public record CycleSharing(boolean actual, boolean periods, boolean ovulation, boolean fertile) {
  public static final CycleSharing ALL = new CycleSharing(true, true, true, true);

  public record Hold(CyclePlan plan, LocalDate through) {
    public boolean active(LocalDate today) {
      return !today.isAfter(through);
    }
  }

  public boolean validFor(Long link) {
    return link != null && (actual || periods || ovulation || fertile);
  }

  private boolean hidesActualDates() {
    return periods && !actual;
  }

  Hold holdAfterEdit(CycleState old, Long link, CyclePlan next, LocalDate today) {
    var before = old.consent(link);
    if (before == null || !before.hidesActualDates() || !hidesActualDates()) return null;
    var published = old.published(today);
    if (published.equals(next)) return null;
    if (old.hold() != null && old.hold().active(today)) return old.hold();
    var forecasts = published.forecast(today);
    if (forecasts.isEmpty()) return null;
    var window = forecasts.getFirst();
    // A late entry for a closed window must not freeze a later cycle.
    if (next.anchor() != null && today.isBefore(window.start())
        && next.anchor().isBefore(window.start().minusDays(published.interval() / 2))
        && !next.anchor().equals(published.anchor())) return null;
    return new Hold(published, window.end());
  }
}
