package com.exciting.vvue.cycle;

import com.exciting.vvue.auth.AuthContext;
import com.exciting.vvue.user.model.Gender;
import com.exciting.vvue.married.MarriedService;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/cycle")
@RequiredArgsConstructor
public class CycleController {
  private final CycleStore store;
  private final MarriedService couples;
  private final Clock clock;

  record Period(@JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate start,
                @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate end) {}
  record Share(boolean actual, boolean periods, boolean ovulation, boolean fertile) {}
  record Plan(LocalDate anchor, int interval, int duration, boolean variable,
              Integer shortest, Integer longest) {
    Plan(LocalDate anchor, int interval, int duration, boolean variable) {
      this(anchor, interval, duration, variable, null, null);
    }
    Plan(LocalDate anchor, int interval, int duration) {
      this(anchor, interval, duration, false);
    }
    // ASRM calendar method: cycle day 1 is the start date. For a cycle
    // of N days, day N-14 is start + (N-15), not start + (N-14).
    boolean supportsEstimate() {
      return !variable && interval >= 21 && interval <= 35;
    }
    List<Period> forecast(LocalDate today) {
      return forecast(today, today.plusYears(1).plusDays(15));
    }
    List<Period> forecast(LocalDate today, LocalDate through) {
      List<Period> result = new ArrayList<>();
      if (anchor == null) return result;
      LocalDate start = anchor.plusDays(interval);
      while (start.plusDays(duration-1).isBefore(today)) start = start.plusDays(interval);
      for (; !start.isAfter(through); start = start.plusDays(interval)) {
        result.add(new Period(start, start.plusDays(duration-1)));
      }
      return result;
    }
  }
  record Hold(Plan plan, LocalDate through) {}
  record Automatic(boolean interval, boolean duration) {
    static final Automatic BOTH = new Automatic(true, true);
    static final Automatic NEITHER = new Automatic(false, false);
  }
  record State(long revision, List<Period> records, Plan plan, Long link, Share share, Hold hold,
               boolean confirmed, Automatic automatic) {
    State {
      // Old payloads have no mode flags. Respect existing customized values.
      if (automatic == null) automatic = new Automatic(plan.interval == 28, plan.duration == 5);
    }
    static State empty() {
      return new State(0, List.of(), new Plan(null,28,5), null,null,null,false,Automatic.BOTH);
    }
    Share consent(Long current) {
      // Legacy rows predate the rollback. Re-enable sharing only after fresh consent.
      return confirmed && current != null && current.equals(link) ? share : null;
    }
    // Persist the manual baseline separately from the calculated plan in a sharing hold.
    Plan effective() {
      return CycleHistory.from(records).apply(plan, automatic);
    }
    Plan published(LocalDate today) {
      return hold != null && !today.isAfter(hold.through) ? hold.plan : effective();
    }
  }
  record Display(boolean enabled, boolean actual, boolean periods, boolean fertile, boolean ovulation) {
    boolean valid() { return !enabled || actual || periods || fertile || ovulation; }
  }
  record DisplayEdit(long owner, long revision, Long link, Display display) {}
  record Edit(long owner, long revision, List<Period> records, int interval, int duration, Long link,
              Share share, Automatic automatic, @JsonInclude(JsonInclude.Include.ALWAYS) Display display) {
    Edit(long owner, long revision, List<Period> records, int interval, int duration, Long link,
         Share share, Automatic automatic) {
      this(owner,revision,records,interval,duration,link,share,automatic,null);
    }
  }
  @JsonInclude(JsonInclude.Include.NON_NULL)
  record Layer(List<Period> actual, List<Period> periods, List<String> ovulation, List<Period> fertile,
               Period startRange, Period ovulationRange, Period fertileRange) {}
  @JsonInclude(JsonInclude.Include.NON_NULL)
  record View(long viewer, Long link, @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate today, Edit mine, Layer personal, Layer partner, CycleHistory history) {}
  record Pair(Long link, Long peer, boolean canEdit) {}

  private Pair pair(long owner) {
    var couple = couples.getMarriedByUserIdWithDetails(owner);
    if (couple != null && couple.getFirst() != null && couple.getSecond() != null
        && couple.isMarried(owner)) {
      boolean first = couple.getFirst().getId().equals(owner);
      var me = first ? couple.getFirst() : couple.getSecond();
      var partner = first ? couple.getSecond() : couple.getFirst();
      return new Pair(couple.getId(),
          partner.getGender() == Gender.FEMALE ? partner.getId() : null,
          me.getGender() == Gender.FEMALE);
    }
    return new Pair(null,null,false);
  }

  private LocalDate today() {
    return LocalDate.now(clock.withZone(ZoneId.of("Asia/Seoul")));
  }

  private Layer layer(State state, Share flags, Plan plan, LocalDate today, boolean owner) {
    if (flags == null) return null;
    var periods = plan.forecast(today);
    var estimates = new ArrayList<LocalDate>();
    // Reconstruct past cycles only for the owner. A peer must only see estimates
    // from the published plan, never the hidden anchors behind a sharing hold.
    if (owner) {
      for (int i = 0; i + 1 < state.records.size(); i++) {
        var prior = new Plan(state.records.get(i).start, state.plan.interval, state.plan.duration);
        prior = CycleHistory.from(state.records.subList(0, i + 1)).apply(prior, state.automatic);
        if (prior.anchor == null || !prior.supportsEstimate()) continue;
        var estimate = prior.anchor.plusDays(prior.interval - 15);
        if (estimate.isBefore(state.records.get(i + 1).start)) estimates.add(estimate);
      }
    }
    // Use a separate horizon from period forecasts. A past estimate is still
    // visible in the current month, including after a predicted period starts.
    if (plan.supportsEstimate() && plan.anchor != null) {
      LocalDate first = today.withDayOfMonth(1);
      if (owner) first = first.minusDays(35);
      for (Period period : plan.forecast(first, today.plusYears(1).plusDays(15))) {
        LocalDate estimate = period.start.minusDays(15);
        if (!estimate.isBefore(first) && !estimate.isAfter(today.plusYears(1))) estimates.add(estimate);
      }
    }
    // Only the next cycle gets a range. The published plan may be frozen;
    // never derive its bounds from newer, private records.
    Period starts = null, ovulation = null, fertile = null;
    if (plan.anchor != null && !plan.supportsEstimate()) {
      LocalDate early = plan.anchor.plusDays(plan.shortest == null ? plan.interval : plan.shortest);
      LocalDate late = plan.anchor.plusDays(plan.longest == null ? plan.interval : plan.longest);
      if (early.isBefore(late) && !late.isBefore(today)) starts = new Period(early, late);
      // NHS describes ovulation as typically 10–16 days before the next period.
      // This envelope is illustrative only. Never extrapolate into a prior cycle.
      LocalDate first = early.minusDays(16);
      LocalDate last = late.minusDays(10);
      if (!first.isBefore(plan.anchor) && !last.isBefore(today.withDayOfMonth(1))) {
        ovulation = new Period(first, last);
        fertile = new Period(first.minusDays(5).isBefore(plan.anchor) ? plan.anchor : first.minusDays(5), last);
      }
    }
    return new Layer(
        flags.actual ? state.records : null,
        flags.periods ? periods : null,
        flags.ovulation ? estimates.stream().map(LocalDate::toString).toList() : null,
        flags.fertile ? estimates.stream().map(day -> new Period(day.minusDays(5), day)).toList() : null,
        flags.periods ? starts : null, flags.ovulation ? ovulation : null, flags.fertile ? fertile : null);
  }

  private ResponseEntity<View> view(State state, Pair pair, LocalDate today) {
    long viewer = AuthContext.getUserId();
    var mine = pair.canEdit ? new Edit(viewer, state.revision,state.records,state.plan.interval,state.plan.duration,
        pair.link,state.consent(pair.link),state.automatic,store.loadDisplay(viewer)) : null;
    State peer = pair.peer == null ? State.empty() : store.load(pair.peer);
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new View(viewer,pair.link,today,mine,
        pair.canEdit ? layer(state,new Share(true,true,true,true),state.effective(),today,true) : null,
        layer(peer,peer.consent(pair.link),peer.published(today),today,false),
        pair.canEdit ? CycleHistory.from(state.records) : null));
  }

  @GetMapping
  @Transactional(readOnly = true)
  public ResponseEntity<View> get() {
    Long owner = AuthContext.getUserId();
    if (owner == null) return ResponseEntity.status(401).build();
    Pair pair = pair(owner);
    return view(pair.canEdit ? store.load(owner) : State.empty(), pair, today());
  }

  private boolean valid(Edit edit, LocalDate today) {
    if (edit.display != null && !edit.display.valid()) return false;
    if (edit.interval < 15 || edit.interval > 365 || edit.duration < 1
        || edit.duration > 364 || edit.records == null || edit.records.size()>2000) return false;
    LocalDate previous = LocalDate.of(1899,12,31);
    for (Period p : edit.records) {
      if (p == null || p.start == null || !p.start.isAfter(previous) || p.start.isAfter(today)) return false;
      previous = p.end == null ? today : p.end;
      if (previous.isBefore(p.start) || previous.isAfter(today)) return false;
    }
    return edit.share == null || (edit.link != null &&
        (edit.share.actual || edit.share.periods || edit.share.ovulation || edit.share.fertile));
  }

  // Keep the previously published timeline, including its original bounds, across repeated edits.
  private Hold freeze(State old, Edit edit, Plan plan, LocalDate today) {
    Share before = old.consent(edit.link);
    if (before == null || !before.periods || before.actual || edit.share == null
        || edit.share.actual || !edit.share.periods || edit.records.isEmpty()) return null;
    Plan published = old.published(today);
    if (published.equals(plan)) return null;
    if (old.hold != null && !today.isAfter(old.hold.through)) return old.hold;
    var forecasts = published.forecast(today);
    if (forecasts.isEmpty()) return null;
    Period window = forecasts.getFirst();
    // A late entry for a window that has already closed must not freeze another cycle.
    if (plan.anchor != null && today.isBefore(window.start) && plan.anchor.isBefore(window.start.minusDays(published.interval / 2))
        && !plan.anchor.equals(published.anchor)) return null;
    return new Hold(published, window.end);
  }

  // Display-only writes never reconcile records, sharing consent or a frozen forecast.
  @PutMapping("/display")
  @Transactional
  public ResponseEntity<View> updateDisplay(@RequestBody DisplayEdit edit) {
    Long owner = AuthContext.getUserId();
    if (owner == null) return ResponseEntity.status(401).build();
    Pair pair = pair(owner);
    if (!pair.canEdit || owner != edit.owner) return ResponseEntity.status(403).build();
    if (edit.display == null || !edit.display.valid() || edit.revision < 0)
      return ResponseEntity.badRequest().build();
    if (!Objects.equals(pair.link,edit.link) || !store.saveDisplay(owner,edit.revision,edit.display))
      return ResponseEntity.status(409).build();
    return view(store.load(owner),pair,today());
  }

  @PutMapping
  @Transactional
  public ResponseEntity<View> update(@RequestBody Edit edit) {
    Long owner = AuthContext.getUserId();
    if (owner == null) return ResponseEntity.status(401).build();
    LocalDate today = today();
    Pair pair = pair(owner);
    if (!pair.canEdit || owner != edit.owner) return ResponseEntity.status(403).build();
    if (!valid(edit,today)) return ResponseEntity.badRequest().build();
    State old = store.load(owner);
    if (!Objects.equals(pair.link,edit.link) || old.revision != edit.revision)
      return ResponseEntity.status(409).build();
    Plan plan = new Plan(edit.records.isEmpty() ? null : edit.records.getLast().start,
        edit.interval,edit.duration);
    // A client predating per-field controls can still explicitly change either value.
    Automatic automatic = edit.automatic != null ? edit.automatic : new Automatic(
        old.automatic.interval && edit.interval == old.plan.interval,
        old.automatic.duration && edit.duration == old.plan.duration);
    var history = CycleHistory.from(edit.records);
    int activeInterval = automatic.interval && history.interval() > 0 ? history.interval() : plan.interval;
    // Allow an unchanged override when new records make the estimate unavailable.
    boolean changedDuration = old.plan.duration != plan.duration || old.automatic.duration;
    if (!automatic.duration && plan.duration >= activeInterval
        && (changedDuration || !automatic.interval || history.cycles() == 0))
      return ResponseEntity.badRequest().build();
    Plan effective = history.apply(plan, automatic);
    State next = new State(old.revision+1, edit.records,plan,pair.link,edit.share,
        freeze(old,edit,effective,today),true,automatic);
    if (!store.save(owner,next)) return ResponseEntity.status(409).build();
    if (edit.display != null) store.setDisplay(owner,edit.display);
    return view(next,pair,today);
  }
}
