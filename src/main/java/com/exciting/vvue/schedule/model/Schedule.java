package com.exciting.vvue.schedule.model;

import com.exciting.vvue.married.model.Married;
import com.exciting.vvue.schedule.dto.req.ScheduleReqDto;
import java.time.LocalDate;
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
    return Schedule.builder()
        .married(married)
        .scheduleDate(scheduleReqDto.getScheduleDate())
        .scheduleName(scheduleReqDto.getScheduleName())
        .repeatCycle(scheduleReqDto.getRepeatCycle())
        .dateType(DateType.NORMAL)
        .build();
  }

  public void updateAnniversaryDate(LocalDate date) {
    this.scheduleDate = date;
  }

  public void updateSchedule(ScheduleReqDto scheduleReqDto) {
    this.scheduleDate = scheduleReqDto.getScheduleDate();
    this.scheduleName = scheduleReqDto.getScheduleName();
    this.repeatCycle = scheduleReqDto.getRepeatCycle();
  }
}
