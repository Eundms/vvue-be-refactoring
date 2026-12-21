package com.exciting.vvue.schedule.dto.req;

import com.exciting.vvue.schedule.model.RepeatCycle;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import com.exciting.vvue.schedule.model.PlannedStop;
import java.util.List;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;

@NoArgsConstructor
@Getter
public class ScheduleReqDto {

  @NotNull(message = "[필수] yyyy-mm-dd 형식")
  private LocalDate scheduleDate;
  private Boolean personal;
  private Boolean allDay;
  @com.fasterxml.jackson.annotation.JsonFormat(pattern = "HH:mm")
  private java.time.LocalTime startTime;
  @com.fasterxml.jackson.annotation.JsonFormat(pattern = "HH:mm")
  private java.time.LocalTime endTime;
  @NotBlank(message = "[필수] scheduleName(1-30)")
  private String scheduleName;
  @NotNull(message = "[필수] repeatCycle(NONREPEAT, MONTHLY, YEARLY")
  private RepeatCycle repeatCycle;

  private List<@NotNull @jakarta.validation.Valid PlannedStop> plannedStops;

  private List<@NotBlank @Size(max = 120) String> plannedPlaces;

  public ScheduleReqDto(LocalDate scheduleDate, String scheduleName, RepeatCycle repeatCycle) {
    this.scheduleDate = scheduleDate;
    this.scheduleName = scheduleName;
    this.repeatCycle = repeatCycle;
  }
}
