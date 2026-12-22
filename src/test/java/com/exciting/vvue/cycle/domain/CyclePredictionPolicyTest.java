package com.exciting.vvue.cycle.domain;

import static com.exciting.vvue.cycle.domain.CycleSettings.DEFAULT;
import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class CyclePredictionPolicyTest {
  private static final long LINK = 3L;
  private static final LocalDate TODAY = LocalDate.of(2027, 1, 23);
  private static final CycleRecord FIRST = new CycleRecord(
      LocalDate.of(2026, 12, 24), LocalDate.of(2026, 12, 28));
  private static final CycleRecord CURRENT = new CycleRecord(TODAY, null);
  private static final CycleSharing PERIODS = new CycleSharing(false, true, false, false);

  @Test
  void privateChangeCannotMovePublishedDatesBeforeTheLastDayEnds() {
    var before = CycleState.empty().revise(List.of(FIRST), DEFAULT, LINK, PERIODS,
        TODAY.minusDays(3)).orElseThrow();
    var after = before.revise(List.of(FIRST, CURRENT), DEFAULT, LINK, PERIODS, TODAY).orElseThrow();
    var lastDay = new CyclePredictionPolicy(LocalDate.of(2027, 1, 25));
    assertEquals(lastDay.shared(before, LINK), lastDay.shared(after, LINK));
    assertEquals(LocalDate.of(2027, 2, 18), lastDay.shared(after, LINK).periods().get(1).start());
    var tomorrow = new CyclePredictionPolicy(LocalDate.of(2027, 1, 26));
    assertEquals(LocalDate.of(2027, 2, 22), tomorrow.shared(after, LINK).periods().getFirst().start());
    assertNull(tomorrow.shared(after, LINK).actual());
  }

  @Test
  void noConsentOrChangedLinkHidesTheEntireProjection() {
    var policy = new CyclePredictionPolicy(TODAY);
    var state = CycleState.empty().revise(List.of(FIRST), DEFAULT, LINK, PERIODS, TODAY).orElseThrow();
    assertNull(policy.shared(state, null));
    assertNull(policy.shared(state, 4L));
    var revoked = state.revise(state.records(), DEFAULT, LINK, null, TODAY).orElseThrow();
    assertNull(policy.shared(revoked, LINK));
  }

  @Test
  void onlyTheOwnerSeesHistoricalEstimates() {
    var policy = new CyclePredictionPolicy(TODAY);
    var state = CycleState.empty().revise(List.of(FIRST, CURRENT), DEFAULT, LINK,
        new CycleSharing(false, false, true, false), TODAY).orElseThrow();
    var history = CycleHistory.from(state.records());
    var personal = policy.personal(state, history);
    var shared = policy.shared(state, LINK);
    assertTrue(personal.ovulation().contains(LocalDate.of(2027, 1, 6)));
    assertFalse(shared.ovulation().contains(LocalDate.of(2027, 1, 6)));
    assertNull(shared.periods());
    assertNull(shared.fertile());
    assertNull(shared.actual());
  }

  @Test
  void overlappingFutureAndUnfinishedRecordsAreRejected() {
    assertTrue(CycleRecord.validTimeline(List.of(FIRST, CURRENT), TODAY));
    assertFalse(CycleRecord.validTimeline(List.of(FIRST, FIRST), TODAY));
    assertFalse(CycleRecord.validTimeline(List.of(new CycleRecord(TODAY.plusDays(1), null)), TODAY));
    assertFalse(CycleRecord.validTimeline(List.of(new CycleRecord(FIRST.start(), null), CURRENT), TODAY));
  }
}
