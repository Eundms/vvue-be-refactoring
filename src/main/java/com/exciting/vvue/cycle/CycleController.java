package com.exciting.vvue.cycle;

import com.exciting.vvue.auth.AuthContext;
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
  record Share(boolean actual, boolean periods, boolean ovulation) {}
  record Plan(LocalDate anchor, int interval, int duration) {
    List<Period> forecast(LocalDate today) {
      List<Period> result = new ArrayList<>();
      if (anchor == null) return result;
      LocalDate start = anchor.plusDays(interval);
      while (start.plusDays(duration-1).isBefore(today)) start = start.plusDays(interval);
      for (; !start.isAfter(today.plusYears(1).plusDays(14)); start = start.plusDays(interval)) {
        result.add(new Period(start, start.plusDays(duration-1)));
      }
      return result;
    }
  }
  record Hold(Plan plan, LocalDate through) {}
  record State(long revision, List<Period> records, Plan plan, Long link, Share share, Hold hold) {
    static State empty() {
      return new State(0, List.of(), new Plan(null,28,5), null,null,null);
    }
    Share consent(Long current) {
      return current != null && current.equals(link) ? share : null;
    }
    Plan published(LocalDate today) {
      return hold != null && !today.isAfter(hold.through) ? hold.plan : plan;
    }
  }
  record Edit(long owner, long revision, List<Period> records, int interval, int duration, Long link, Share share) {}
  @JsonInclude(JsonInclude.Include.NON_NULL)
  record Layer(List<Period> actual, List<Period> periods, List<String> ovulation) {}
  record View(@JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate today, Edit mine, Layer personal, Layer partner) {}
  record Pair(Long link, Long peer) {}

  private Pair pair(long owner) {
    var couple = couples.getMarriedByUserIdWithDetails(owner);
    if (couple != null && couple.getFirst() != null && couple.getSecond() != null
        && couple.isMarried(owner)) {
      return new Pair(couple.getId(), couple.getPeerId(owner));
    }
    return new Pair(null,null);
  }

  private LocalDate today() {
    return LocalDate.now(clock.withZone(ZoneId.of("Asia/Seoul")));
  }

  private Layer layer(State state, Share flags, Plan plan, LocalDate today) {
    if (flags == null) return null;
    var periods = plan.forecast(today);
    return new Layer(flags.actual ? state.records : null, flags.periods ? periods : null,
        flags.ovulation ? periods.stream().map(p -> p.start.minusDays(14))
            .filter(day -> !day.isBefore(today)).map(LocalDate::toString).toList() : null);
  }

  private ResponseEntity<View> view(State state, Pair pair, LocalDate today) {
    var mine = new Edit(AuthContext.getUserId(), state.revision,state.records,state.plan.interval,state.plan.duration,
        pair.link,state.consent(pair.link));
    State peer = pair.peer == null ? State.empty() : store.load(pair.peer);
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new View(today,mine,
        layer(state,new Share(true,true,true),state.plan,today),
        layer(peer,peer.consent(pair.link),peer.published(today),today)));
  }

  @GetMapping
  @Transactional(readOnly = true)
  public ResponseEntity<View> get() {
    Long owner = AuthContext.getUserId();
    if (owner == null) return ResponseEntity.status(401).build();
    return view(store.load(owner), pair(owner), today());
  }

  private boolean valid(Edit edit, LocalDate today) {
    if (edit.interval < 15 || edit.interval > 365 || edit.duration < 1
        || edit.duration >= edit.interval || edit.records == null || edit.records.size()>2000) return false;
    LocalDate previous = LocalDate.of(1899,12,31);
    for (Period p : edit.records) {
      if (p == null || p.start == null || !p.start.isAfter(previous) || p.start.isAfter(today)) return false;
      previous = p.end == null ? today : p.end;
      if (previous.isBefore(p.start) || previous.isAfter(today)) return false;
    }
    return edit.share == null || (edit.link != null &&
        (edit.share.actual || edit.share.periods || edit.share.ovulation));
  }

  // Keep the previously published timeline, including its original averages, across repeated edits.
  private Hold freeze(State old, Edit edit, Plan plan, LocalDate today) {
    Share before = old.consent(edit.link);
    if (before == null || !before.periods || before.actual || edit.share == null
        || edit.share.actual || !edit.share.periods || plan.anchor == null) return null;
    Plan published = old.published(today);
    if (published.equals(plan)) return null;
    var forecasts = published.forecast(today);
    if (forecasts.isEmpty()) return null;
    Period window = forecasts.getFirst();
    // A late entry for a window that has already closed must not freeze another cycle.
    if (today.isBefore(window.start) && plan.anchor.isBefore(window.start.minusDays(published.interval / 2))
        && !plan.anchor.equals(published.anchor)) return null;
    return new Hold(published, window.end);
  }

  @PutMapping
  @Transactional
  public ResponseEntity<View> update(@RequestBody Edit edit) {
    Long owner = AuthContext.getUserId();
    if (owner == null) return ResponseEntity.status(401).build();
    LocalDate today = today();
    if (owner != edit.owner) return ResponseEntity.status(403).build();
    if (!valid(edit,today)) return ResponseEntity.badRequest().build();
    Pair pair = pair(owner);
    State old = store.load(owner);
    if (!Objects.equals(pair.link,edit.link) || old.revision != edit.revision)
      return ResponseEntity.status(409).build();
    Plan plan = new Plan(edit.records.isEmpty() ? null : edit.records.getLast().start,
        edit.interval,edit.duration);
    State next = new State(old.revision+1, edit.records,plan,pair.link,edit.share,
        freeze(old,edit,plan,today));
    if (!store.save(owner,next)) return ResponseEntity.status(409).build();
    return view(next,pair,today);
  }
}
