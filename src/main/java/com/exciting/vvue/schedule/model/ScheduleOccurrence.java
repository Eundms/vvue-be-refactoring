package com.exciting.vvue.schedule.model;

import com.exciting.vvue.common.persistence.CalendarDateJdbcType;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcType;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.type.SqlTypes;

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
  @JdbcTypeCode(SqlTypes.JSON)
  private List<PlannedStop> stops;

  ScheduleOccurrence(Schedule series, LocalDate day) {
    this.series = series;
    this.sourceScheduleId = series.getId();
    this.marriedId = series.getMarried().getId();
    this.originalDate = day;
    this.visitDate = day;
  }

  void setStops(List<PlannedStop> value) {
    stops = List.copyOf(value);
  }
}
