package com.exciting.vvue.cycle.service;

import static com.exciting.vvue.cycle.service.CycleService.Rejection.*;

import com.exciting.vvue.cycle.domain.CycleHistory;
import com.exciting.vvue.cycle.domain.CyclePredictionPolicy;
import com.exciting.vvue.cycle.domain.CycleState;
import com.exciting.vvue.cycle.dto.request.CycleEdit;
import com.exciting.vvue.cycle.dto.request.DisplayEdit;
import com.exciting.vvue.cycle.dto.response.CycleView;
import com.exciting.vvue.cycle.dto.response.CycleView.Layer;
import com.exciting.vvue.cycle.dto.response.CycleView.Mine;
import com.exciting.vvue.cycle.repository.CycleRepository;
import com.exciting.vvue.married.MarriedService;
import com.exciting.vvue.user.model.Gender;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CycleService {
  private final CycleRepository repository;
  private final MarriedService couples;
  private final Clock clock;

  public sealed interface Result permits Success, Rejection {}
  public record Success(CycleView view) implements Result {}
  public enum Rejection implements Result { FORBIDDEN, INVALID, CONFLICT }

  private record Access(Long link, Long peer, boolean canEdit) {}

  private Access access(long viewer) {
    var couple = couples.getMarriedByUserIdWithDetails(viewer);
    if (couple == null || couple.getFirst() == null || couple.getSecond() == null
        || !couple.isMarried(viewer)) return new Access(null, null, false);
    boolean first = couple.getFirst().getId().equals(viewer);
    var me = first ? couple.getFirst() : couple.getSecond();
    var partner = first ? couple.getSecond() : couple.getFirst();
    return new Access(couple.getId(), partner.getGender() == Gender.FEMALE ? partner.getId() : null,
        me.getGender() == Gender.FEMALE);
  }

  private LocalDate today() {
    return LocalDate.now(clock.withZone(ZoneId.of("Asia/Seoul")));
  }

  @Transactional(readOnly = true)
  public Result get(long viewer) {
    var access = access(viewer);
    var state = access.canEdit() ? repository.load(viewer) : null;
    return view(viewer, access, state, today());
  }

  @Transactional
  public Result updateDisplay(long viewer, DisplayEdit edit) {
    var access = access(viewer);
    if (!access.canEdit() || viewer != edit.owner()) return FORBIDDEN;
    if (!edit.valid()) return INVALID;
    if (!Objects.equals(access.link(), edit.link())
        || !repository.saveDisplay(viewer, edit.revision(), edit.display())) return CONFLICT;
    return view(viewer, access, repository.load(viewer), today());
  }

  @Transactional
  public Result update(long viewer, CycleEdit edit) {
    var access = access(viewer);
    if (!access.canEdit() || viewer != edit.owner()) return FORBIDDEN;
    var today = today();
    if (!edit.valid(today)) return INVALID;
    var old = repository.load(viewer);
    if (!Objects.equals(access.link(), edit.link()) || old.revision() != edit.revision()) return CONFLICT;
    var settings = old.settings().change(edit.interval(), edit.duration(), edit.automatic());
    var next = old.revise(edit.records(), settings, access.link(), edit.share(), today);
    if (next.isEmpty()) return INVALID;
    if (!repository.save(viewer, next.get(), edit.display())) return CONFLICT;
    return view(viewer, access, next.get(), today);
  }

  private Success view(long viewer, Access access, CycleState state, LocalDate today) {
    var policy = new CyclePredictionPolicy(today);
    var peer = access.peer() == null ? null
        : policy.shared(repository.load(access.peer()), access.link());
    var history = state == null ? null : CycleHistory.from(state.records());
    var mine = state == null ? null
        : Mine.from(viewer, access.link(), state, repository.loadDisplay(viewer));
    var personal = state == null ? null : policy.personal(state, history);
    return new Success(new CycleView(viewer, access.link(), today, mine,
        Layer.from(personal), Layer.from(peer), history));
  }
}
