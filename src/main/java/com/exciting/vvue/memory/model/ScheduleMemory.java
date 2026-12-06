package com.exciting.vvue.memory.model;

import com.exciting.vvue.married.model.Married;
import com.exciting.vvue.schedule.model.ScheduleOccurrence;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Setter
@Getter
@NoArgsConstructor
@EntityListeners(AuditingEntityListener.class)
@Entity
@Table(name = "SCHEDULEMEMORY", indexes = {
    @Index(name = "idx_married_id_id", columnList = "married_id, id"),
    @Index(name = "idx_schedule_id_married_id_schedule_date", columnList = "schedule_id, married_id, schedule_date"),
    @Index(name = "idx_schedule_date", columnList = "schedule_date")
})

public class ScheduleMemory {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @jakarta.persistence.OneToOne(fetch = FetchType.LAZY, cascade = CascadeType.PERSIST, optional = false)
  @JoinColumn(name = "occurrence_id", nullable = false, unique = true)
  private ScheduleOccurrence occurrence;

  @Column(name = "schedule_id")
  private Long scheduleId;
  private String scheduleName;

  @org.hibernate.annotations.JdbcType(com.exciting.vvue.common.persistence.CalendarDateJdbcType.class)
  @Column(name = "schedule_date")
  private LocalDate scheduleDate;

  @OneToMany(mappedBy = "scheduleMemory", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
  private List<UserMemory> userMemories;

  @OneToMany(mappedBy = "scheduleMemory", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
  private List<PlaceMemory> placeMemories;

  @ManyToOne(fetch = FetchType.EAGER)
  @JoinColumn(name = "married_id", nullable = false)
  private Married married;

  @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.LOCAL_DATE_TIME)
  @jakarta.persistence.Column(insertable = false, updatable = false)
  private LocalDateTime createdAt;

  @CreatedDate
  private java.time.Instant createdAtUtc;

  @Builder
  public ScheduleMemory(Long id, Long scheduleId, String scheduleName, LocalDate scheduleDate,
      Married married) {
    this.id = id;
    this.scheduleId = scheduleId;
    this.scheduleName = scheduleName;
    this.scheduleDate = scheduleDate;
    this.married = married;
  }

  public LocalDate getScheduleDate() {
    return occurrence.getVisitDate();
  }

  public Long getScheduleId() {
    return occurrence.getSourceScheduleId();
  }

  public static ScheduleMemory with(ScheduleOccurrence occurrence, Married married) {
    var memory = ScheduleMemory.builder()
        .scheduleId(occurrence.getSourceScheduleId())
        .scheduleName(occurrence.getSeries().getScheduleName())
        .scheduleDate(occurrence.getVisitDate())
        .married(married)
        .build();
    memory.occurrence = occurrence;
    return memory;
  }
  private Long letterAuthorId;
  private String previewPalette;

  public boolean lockedFor(Long viewer) {
    return letterAuthorId != null && !letterAuthorId.equals(viewer)
        && userMemories.stream().noneMatch(entry -> entry.getUser().getId().equals(viewer));
  }

  public String letterSender() {
    return married.getFirst().getId().equals(letterAuthorId)
        ? married.getFirst().getNickname() : married.getSecond().getNickname();
  }

}
