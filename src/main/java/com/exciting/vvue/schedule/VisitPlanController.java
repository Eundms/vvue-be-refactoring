package com.exciting.vvue.schedule;

import com.exciting.vvue.common.annotation.AuthenticatedMarried;
import com.exciting.vvue.common.annotation.AuthenticatedUser;
import com.exciting.vvue.common.annotation.RequireMarried;
import com.exciting.vvue.common.exception.ErrorCode;
import com.exciting.vvue.common.exception.VvueException;
import com.exciting.vvue.married.model.Married;
import com.exciting.vvue.notification.NotificationService;
import com.exciting.vvue.notification.model.EventType;
import com.exciting.vvue.schedule.dto.res.ScheduleResDto;
import com.exciting.vvue.schedule.model.*;
import com.exciting.vvue.schedule.repository.jpa.ScheduleJpaRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequireMarried
@RequiredArgsConstructor
@RequestMapping("/schedules/{id}/visits/{date}")
public class VisitPlanController {
  private final ScheduleJpaRepository schedules;
  private final NotificationService notifications;

  public record VisitRequest(@NotNull List<@Valid @NotNull PlannedStop> plannedStops) {}

  @GetMapping
  @Transactional(readOnly=true)
  public ScheduleResDto get(@PathVariable Long id, @PathVariable LocalDate date,
      @AuthenticatedMarried Married married) {
    var schedule = schedules.findByIdAndMarriedId(id, married.getId())
        .orElseThrow(() -> new VvueException(ErrorCode.SCHEDULE_NOT_FOUND));
    checkDate(schedule, date);
    return ScheduleResDto.forVisit(schedule, date);
  }

  @PutMapping
  @Transactional
  public ScheduleResDto update(@PathVariable Long id, @PathVariable LocalDate date,
      @AuthenticatedMarried Married married, @AuthenticatedUser Long userId,
      @RequestBody @Valid VisitRequest request) {
    var schedule = schedules.lockVisitSchedule(id, married.getId())
        .orElseThrow(() -> new VvueException(ErrorCode.SCHEDULE_NOT_FOUND));
    checkDate(schedule, date);
    if (schedule.getRepeatCycle() == RepeatCycle.NONREPEAT) throw new VvueException(ErrorCode.BAD_REQUEST);
    schedule.checkEditor(userId);
    schedule.planVisit(date, request.plannedStops());
    schedules.flush();
    if (schedule.getPersonalOwnerId() == null) notifications.sendPlaceChange(married.getPeerId(userId), id, schedule.getScheduleName(), date.toString(),
        "/calendar?date=" + date);
    return ScheduleResDto.forVisit(schedule, date);
  }

  private void checkDate(Schedule schedule, LocalDate date) {
    if (!ScheduleOccurrences.occursOn(schedule, date)) throw new VvueException(ErrorCode.SCHEDULE_NOT_FOUND);
  }
}
