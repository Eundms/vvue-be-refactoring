package com.exciting.vvue.schedule.model;

import com.exciting.vvue.married.model.Married;
import com.exciting.vvue.schedule.dto.req.ScheduleReqDto;
import java.time.LocalDate;
import java.util.List;
import com.exciting.vvue.common.persistence.CalendarDateJdbcType;
import org.hibernate.annotations.JdbcType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Entity
@Getter
@ToString
@NoArgsConstructor
public class Schedule {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn
  private Married married;
  @JdbcType(CalendarDateJdbcType.class)
  private LocalDate scheduleDate;
  @Column(length = 60)
  private String scheduleName;
  @JdbcType(CalendarDateJdbcType.class)
  private LocalDate repeatThrough;

  public void endRepeat(LocalDate lastDay) {
    if (repeatThrough == null || lastDay.isBefore(repeatThrough)) repeatThrough = lastDay;
  }

  @jakarta.persistence.ElementCollection
  @jakarta.persistence.CollectionTable(name = "schedule_stop", joinColumns = @JoinColumn(name = "schedule_id"))
  @jakarta.persistence.OrderColumn(name = "stop_position")
  @org.hibernate.annotations.BatchSize(size = 50)
  private List<PlannedStop> plannedStops = new java.util.ArrayList<>();

  public List<String> getPlannedPlaces() {
    return plannedStops.stream().map(PlannedStop::name).toList();
  }

  public ScheduleOccurrence visitOn(LocalDate day) {
    if (repeatCycle == RepeatCycle.NONREPEAT) {
      return occurrences.values().stream().filter(v -> v.getVisitDate().equals(day)).findFirst().orElse(null);
    }
    return occurrences.get(day);
  }

  @jakarta.persistence.OneToMany(mappedBy = "series", cascade = jakarta.persistence.CascadeType.PERSIST)
  @jakarta.persistence.MapKey(name = "originalDate")
  @ToString.Exclude
  private java.util.Map<LocalDate, ScheduleOccurrence> occurrences = new java.util.HashMap<>();

  public ScheduleOccurrence occurrenceFor(LocalDate day) {
    var current = visitOn(day);
    if (current != null) return current;
    return occurrences.computeIfAbsent(day, key -> new ScheduleOccurrence(this, key));
  }

  public void planVisit(LocalDate date, List<PlannedStop> stops) {
    occurrenceFor(date).setStops(stops);
  }

  @Enumerated(EnumType.STRING)
  @Column(columnDefinition = "char(12)")
  private RepeatCycle repeatCycle;
  @Enumerated(EnumType.STRING)
  @Column(columnDefinition = "char(20)")
  private DateType dateType;

  @Builder
  public Schedule(Long id, Married married, LocalDate scheduleDate, String scheduleName,
      RepeatCycle repeatCycle,
      DateType dateType) {
    this.id = id;
    this.married = married;
    this.scheduleDate = scheduleDate;
    this.scheduleName = scheduleName;
    this.repeatCycle = repeatCycle;
    this.dateType = dateType;
  }

  public static Schedule marryAll(Married married, LocalDate date, DateType dateType) {
    return Schedule.builder()
        .married(married)
        .scheduleName(dateType.getDescription())
        .scheduleDate(date)
        .repeatCycle(RepeatCycle.YEARLY)
        .dateType(dateType)
        .build();
  }

  public static Schedule from(ScheduleReqDto scheduleReqDto, Married married) {
    Schedule schedule = Schedule.builder()
        .married(married)
        .scheduleDate(scheduleReqDto.getScheduleDate())
        .scheduleName(scheduleReqDto.getScheduleName())
        .repeatCycle(scheduleReqDto.getRepeatCycle())
        .dateType(DateType.NORMAL)
        .build();
    schedule.updatePlannedPlaces(scheduleReqDto);
    return schedule;
  }

  private void updatePlannedPlaces(ScheduleReqDto request) {
    if (request.getPlannedStops() != null) {
      plannedStops.clear();
      plannedStops.addAll(request.getPlannedStops());
    } else if (request.getPlannedPlaces() != null && !request.getPlannedPlaces().equals(getPlannedPlaces())) {
      plannedStops.clear();
      request.getPlannedPlaces().forEach(name -> plannedStops.add(new PlannedStop(name, null, null)));
    }
  }

  public void updateAnniversaryDate(LocalDate date) {
    this.scheduleDate = date;
  }

  public void updateSchedule(ScheduleReqDto scheduleReqDto) {
    if (repeatCycle == RepeatCycle.NONREPEAT && scheduleReqDto.getRepeatCycle() == RepeatCycle.NONREPEAT) {
      var visit = visitOn(scheduleDate);
      if (visit != null) visit.moveTo(scheduleReqDto.getScheduleDate());
    }
    updatePlannedPlaces(scheduleReqDto);
    this.scheduleDate = scheduleReqDto.getScheduleDate();
    this.scheduleName = scheduleReqDto.getScheduleName();
    this.repeatCycle = scheduleReqDto.getRepeatCycle();
  }
}
