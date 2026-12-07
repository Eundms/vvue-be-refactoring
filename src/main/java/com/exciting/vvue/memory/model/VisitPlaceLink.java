package com.exciting.vvue.memory.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor
@Table(uniqueConstraints=@UniqueConstraint(columnNames={"memory_id","source_id"}))
public class VisitPlaceLink {
  @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
  private Long id;
  @ManyToOne(fetch=FetchType.LAZY, optional=false)
  @JoinColumn(name="memory_id")
  @org.hibernate.annotations.OnDelete(action=org.hibernate.annotations.OnDeleteAction.CASCADE)
  private ScheduleMemory memory;
  @Column(name="source_id",nullable=false)
  private Long sourceId;
  @Embedded
  private MapPlaceLink.Destination destination;

  public VisitPlaceLink(ScheduleMemory memory, Long sourceId) {
    this.memory = memory;
    this.sourceId = sourceId;
  }

  public void pointTo(MapPlaceLink.Destination destination) {
    this.destination = destination;
  }
}
