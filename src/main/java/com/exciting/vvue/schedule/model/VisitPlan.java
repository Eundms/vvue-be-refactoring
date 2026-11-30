package com.exciting.vvue.schedule.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Embeddable
@Getter
@NoArgsConstructor
public class VisitPlan {
  @JdbcTypeCode(SqlTypes.JSON)
  @Column(nullable=false)
  private List<PlannedStop> stops;

  VisitPlan(List<PlannedStop> stops) {
    this.stops = List.copyOf(stops);
  }
}
