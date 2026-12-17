package com.exciting.vvue.married.model;

import com.exciting.vvue.picture.model.Picture;
import com.exciting.vvue.user.model.User;
import java.time.LocalDate;
import com.exciting.vvue.common.persistence.CalendarDateJdbcType;
import org.hibernate.annotations.JdbcType;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;

@Entity
@Getter
@Setter
@DynamicUpdate
@NoArgsConstructor
@Table(name = "MARRIED", uniqueConstraints = {
    @UniqueConstraint(name = "unique_first_second", columnNames = {"first_id", "second_id"})
})
public class Married {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;
  @JdbcType(CalendarDateJdbcType.class)
  private LocalDate marriedDay;
  private String homeDayName;
  @JdbcType(CalendarDateJdbcType.class)
  private LocalDate homeDayDate;

  private java.time.Instant homePhotoSince;

  @OneToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "picture_id")

  private Picture picture; // pictureId

  @OneToOne(fetch = FetchType.LAZY)
  @JoinColumn(nullable = false)
  private User first;

  @OneToOne(fetch = FetchType.LAZY)
  @JoinColumn(nullable = false)
  private User second;

  @Builder
  public Married(Long id, LocalDate marriedDay, Picture picture, User first, User second) {
    this.id = id;
    this.marriedDay = marriedDay;
    this.picture = picture;
    this.first = first;
    this.second = second;
  }

  public boolean isMarried(Long userId) { // 두명이 부부인지 확인
    return first != null && first.getId().equals(userId)
        || second != null && second.getId().equals(userId);
  }

  public boolean isAllInfoUpdated() {
    return !(this.getFirst() == null || this.getSecond() == null
        || this.getMarriedDay() == null);
  }

  public Long getPeerId(Long userId) {
    if (this.getSecond().getId().equals(userId)) {
      return this.getFirst().getId();
    }
    return this.getSecond().getId();
  }
}
