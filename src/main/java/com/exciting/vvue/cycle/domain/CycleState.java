package com.exciting.vvue.cycle.domain;

import com.exciting.vvue.cycle.domain.CycleSharing.Hold;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public record CycleState(long revision, List<CycleRecord> records, CycleSettings settings,
                         Long link, CycleSharing share, Hold hold, boolean confirmed) {
  public CycleState {
    records = List.copyOf(records);
  }

  public static CycleState empty() {
    return new CycleState(0, List.of(), CycleSettings.DEFAULT, null, null, null, false);
  }

  public CycleSharing consent(Long current) {
    return confirmed && current != null && current.equals(link) ? share : null;
  }

  CyclePlan effective(CycleHistory history) {
    LocalDate anchor = records.isEmpty() ? null : records.getLast().start();
    return history.plan(anchor, settings);
  }

  public CyclePlan published(LocalDate today) {
    return hold != null && hold.active(today) ? hold.plan() : effective(CycleHistory.from(records));
  }

  public Optional<CycleState> revise(List<CycleRecord> dates, CycleSettings nextSettings,
                                     Long currentLink, CycleSharing sharing, LocalDate today) {
    var history = CycleHistory.from(dates);
    if (!nextSettings.accepts(history, settings)) return Optional.empty();
    Hold nextHold = null;
    if (sharing != null && !dates.isEmpty()) {
      var next = history.plan(dates.getLast().start(), nextSettings);
      nextHold = sharing.holdAfterEdit(this, currentLink, next, today);
    }
    return Optional.of(new CycleState(revision + 1, dates, nextSettings, currentLink, sharing,
        nextHold, true));
  }
}
