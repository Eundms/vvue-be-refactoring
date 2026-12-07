package com.exciting.vvue.schedule.model;

import com.exciting.vvue.common.persistence.CalendarDateJdbcType;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcType;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Getter
@NoArgsConstructor
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"married_id","source_schedule_id","original_date"}))
public class ScheduleOccurrence {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "series_id")
  @OnDelete(action = OnDeleteAction.SET_NULL)
  private Schedule series;
  @Column(name = "married_id", nullable = false, updatable = false)
  private Long marriedId;
  @Column(name = "source_schedule_id", nullable = false, updatable = false)
  private Long sourceScheduleId;
  @JdbcType(CalendarDateJdbcType.class)
  @Column(name = "original_date", nullable = false, updatable = false)
  private LocalDate originalDate;
  @JdbcType(CalendarDateJdbcType.class)
  @Column(nullable = false)
  private LocalDate visitDate;
  public enum StopMode { INHERIT, CUSTOM }
  public enum Status { ACTIVE, CANCELLED }

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private StopMode stopMode = StopMode.INHERIT;
  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private Status status = Status.ACTIVE;
  @ElementCollection
  @CollectionTable(name = "occurrence_stop", joinColumns = @JoinColumn(name = "occurrence_id"))
  @OrderColumn(name = "stop_position")
  @org.hibernate.annotations.BatchSize(size = 50)
  private List<PlannedStop> stops = new java.util.ArrayList<>();

  void moveTo(LocalDate date) { visitDate = date; }

  public void detachFromSeries() {
    series = null;
    cancel();
  }

  public void cancel() { status = Status.CANCELLED; }


  ScheduleOccurrence(Schedule series, LocalDate day) {
    this.series = series;
    this.sourceScheduleId = series.getId();
    this.marriedId = series.getMarried().getId();
    this.originalDate = day;
    this.visitDate = day;
  }

  void setStops(List<PlannedStop> value) {
    stopMode = StopMode.CUSTOM;
    stops.clear();
    stops.addAll(value);
  }
}
