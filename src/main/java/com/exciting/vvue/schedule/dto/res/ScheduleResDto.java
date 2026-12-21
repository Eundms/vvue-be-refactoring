package com.exciting.vvue.schedule.dto.res;

import com.exciting.vvue.schedule.model.DateType;
import com.exciting.vvue.schedule.model.RepeatCycle;
import com.exciting.vvue.schedule.model.Schedule;
import java.time.LocalDate;
import com.exciting.vvue.schedule.model.PlannedStop;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
public class ScheduleResDto {

  private Long id;
  private Long personalOwnerId;
  private String ownerNickname;
  private int ownerSlot;
  private String startTime;
  private String endTime;
  private Long marriedId;
  private Long occurrenceId;
  private String scheduleDate;
  private String curDate;
  private String scheduleName;
  private RepeatCycle repeatCycle;
  private DateType dateType;
  private java.util.List<String> plannedPlaces;
  private java.util.List<PlannedStop> plannedStops;

  @Builder
  public ScheduleResDto(Long id, Long marriedId, String scheduleDate, String scheduleName,
      RepeatCycle repeatCycle,
      DateType dateType) {
    this.id = id;
    this.marriedId = marriedId;
    this.curDate = scheduleDate;
    this.scheduleDate = scheduleDate;
    this.scheduleName = scheduleName;
    this.repeatCycle = repeatCycle;
    this.dateType = dateType;
  }

  public static ScheduleResDto from(Schedule schedule) {
    ScheduleResDto dto = ScheduleResDto.builder()
        .id(schedule.getId())
        .marriedId(schedule.getMarried().getId())
        .scheduleDate(schedule.getScheduleDate().toString())
        .scheduleName(schedule.getScheduleName())
        .repeatCycle(schedule.getRepeatCycle())
        .dateType(schedule.getDateType())
        .build();
    dto.personalOwnerId = schedule.getPersonalOwnerId();
    if (dto.personalOwnerId != null) {
      var pair = schedule.getMarried();
      dto.ownerSlot = dto.personalOwnerId.equals(pair.getFirst().getId()) ? 1 : 2;
      dto.ownerNickname = (dto.ownerSlot == 1 ? pair.getFirst() : pair.getSecond()).getNickname();
    }
    if (schedule.getStartTime() != null) dto.startTime = schedule.getStartTime().toString();
    if (schedule.getEndTime() != null) dto.endTime = schedule.getEndTime().toString();
    dto.plannedPlaces = schedule.getPlannedPlaces() == null ? java.util.List.of() : schedule.getPlannedPlaces();
    dto.plannedStops = java.util.List.copyOf(schedule.getPlannedStops());
    return dto;
  }

  public static ScheduleResDto forVisit(Schedule schedule, LocalDate date) {
    ScheduleResDto dto = from(schedule).setCurDate(date);
    var plan = schedule.visitOn(date);
    dto.occurrenceId = plan == null ? null : plan.getId();
    dto.plannedStops = plan == null ? java.util.List.of() : java.util.List.copyOf(plan.getStops());
    dto.plannedPlaces = dto.plannedStops.stream().map(PlannedStop::name).toList();
    return dto;
  }

  public ScheduleResDto setCurDate(LocalDate date) {
    this.curDate = date.toString();
    return this;
  }
}
