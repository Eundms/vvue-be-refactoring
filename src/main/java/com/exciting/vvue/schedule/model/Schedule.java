package com.exciting.vvue.schedule.model;

import com.exciting.vvue.married.model.Married;
import com.exciting.vvue.schedule.dto.req.ScheduleReqDto;
import java.time.LocalDate;
import com.exciting.vvue.common.exception.ErrorCode;
import com.exciting.vvue.common.exception.VvueException;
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
  @Column(name = "personal_owner_id")
  private Long personalOwnerId;
  @Column(name = "start_time")
  private java.time.LocalTime startTime;
  @Column(name = "end_time")
  private java.time.LocalTime endTime;

  public void checkEditor(Long userId) {
    if (personalOwnerId != null && !personalOwnerId.equals(userId)) {
      throw new VvueException(ErrorCode.FORBIDDEN_ACCESS);
    }
  }

  private void applyTime(ScheduleReqDto request) {
    var start = request.getStartTime();
    var end = request.getEndTime();
    if (request.getAllDay() == null && start == null && end == null) return;
    if (Boolean.TRUE.equals(request.getAllDay())) {
      startTime = null;
      endTime = null;
      return;
    }
    if (start == null || (end != null && !end.isAfter(start))) {
      throw new VvueException(ErrorCode.BAD_REQUEST);
    }
    startTime = start;
    endTime = end;
  }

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
    if (repeatThrough != null && !lastDay.isBefore(repeatThrough)) return;
    repeatThrough = lastDay;
    rules.removeIf(rule -> rule.effectiveFrom().isAfter(lastDay));
    if (!rules.isEmpty()) {
      int last = rules.size() - 1;
      var rule = rules.get(last);
      if (rule.effectiveUntil() == null || rule.effectiveUntil().isAfter(lastDay))
        rules.set(last, new ScheduleRule(rule.effectiveFrom(), lastDay, rule.frequency()));
    }
  }

  @jakarta.persistence.ElementCollection
  @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.CASCADE)
  @jakarta.persistence.CollectionTable(name = "schedule_rule", joinColumns = @JoinColumn(name = "schedule_id"))
  @jakarta.persistence.OrderColumn(name = "rule_position")
  private List<ScheduleRule> rules = new java.util.ArrayList<>();

  public List<PlannedStop> getPlannedStops() {
    var visit = visitOn(scheduleDate);
    return visit == null ? List.of() : List.copyOf(visit.getStops());
  }

  public List<String> getPlannedPlaces() {
    return getPlannedStops().stream().map(PlannedStop::name).toList();
  }

  public ScheduleOccurrence visitOn(LocalDate day) {
    var byOrigin = occurrences.get(day);
    if (byOrigin != null && byOrigin.getVisitDate().equals(day)) return byOrigin;
    return occurrences.values().stream().filter(v -> v.getVisitDate().equals(day)).findFirst().orElse(null);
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
    if (repeatCycle != null && repeatCycle != RepeatCycle.NONREPEAT && scheduleDate != null)
      rules.add(new ScheduleRule(scheduleDate, null, repeatCycle));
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
    return from(scheduleReqDto, married, null);
  }

  public static Schedule from(ScheduleReqDto scheduleReqDto, Married married, Long userId) {
    Schedule schedule = Schedule.builder()
        .married(married)
        .scheduleDate(scheduleReqDto.getScheduleDate())
        .scheduleName(scheduleReqDto.getScheduleName())
        .repeatCycle(scheduleReqDto.getRepeatCycle())
        .dateType(DateType.NORMAL)
        .build();

    if (Boolean.TRUE.equals(scheduleReqDto.getPersonal())) {
      if (userId == null) throw new VvueException(ErrorCode.FORBIDDEN_ACCESS);
      schedule.personalOwnerId = userId;
    }
    schedule.applyTime(scheduleReqDto);
    return schedule;
  }

  public void initializeVisit(ScheduleReqDto request) {
    occurrenceFor(scheduleDate);
    if (request != null) updatePlannedPlaces(request);
  }

  private void updatePlannedPlaces(ScheduleReqDto request) {
    if (request.getPlannedStops() != null) {
      planVisit(scheduleDate, request.getPlannedStops());
    } else if (request.getPlannedPlaces() != null && !request.getPlannedPlaces().equals(getPlannedPlaces())) {
      planVisit(scheduleDate, request.getPlannedPlaces().stream()
          .map(name -> new PlannedStop(name, null, null)).toList());
    }
  }

  private void changeRule(LocalDate date, RepeatCycle frequency) {
    if (scheduleDate.equals(date) && repeatCycle == frequency) return;
    rules.removeIf(rule -> !rule.effectiveFrom().isBefore(date));
    if (!rules.isEmpty()) {
      int last = rules.size() - 1;
      var previous = rules.get(last);
      var until = date.minusDays(1);
      if (previous.effectiveUntil() == null || previous.effectiveUntil().isAfter(until))
        rules.set(last, new ScheduleRule(previous.effectiveFrom(), until, previous.frequency()));
    }
    if (frequency != RepeatCycle.NONREPEAT) rules.add(new ScheduleRule(date, null, frequency));
    repeatThrough = null;
  }

  public void updateAnniversaryDate(LocalDate date) {
    changeRule(date, repeatCycle);
    this.scheduleDate = date;
    initializeVisit(null);
  }

  public void updateSchedule(ScheduleReqDto scheduleReqDto) {
    if (scheduleReqDto.getPersonal() != null && scheduleReqDto.getPersonal() != (personalOwnerId != null)) {
      throw new VvueException(ErrorCode.BAD_REQUEST);
    }
    applyTime(scheduleReqDto);
    if (repeatCycle == RepeatCycle.NONREPEAT && scheduleReqDto.getRepeatCycle() == RepeatCycle.NONREPEAT) {
      var visit = visitOn(scheduleDate);
      if (visit != null) visit.moveTo(scheduleReqDto.getScheduleDate());
    }
    changeRule(scheduleReqDto.getScheduleDate(), scheduleReqDto.getRepeatCycle());
    this.scheduleDate = scheduleReqDto.getScheduleDate();
    this.scheduleName = scheduleReqDto.getScheduleName();
    this.repeatCycle = scheduleReqDto.getRepeatCycle();
    initializeVisit(scheduleReqDto);
  }
}
