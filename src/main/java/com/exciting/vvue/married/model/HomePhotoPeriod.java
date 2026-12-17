package com.exciting.vvue.married.model;

import com.exciting.vvue.picture.model.Picture;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(name = "home_photo_period", indexes = @Index(name = "ix_home_period", columnList = "married_id,id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class HomePhotoPeriod {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "married_id")
  @OnDelete(action = OnDeleteAction.CASCADE)
  private Married married;
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "picture_id")
  private Picture picture;
  private Instant startedAt;
  private Instant endedAt;

  public HomePhotoPeriod(Married married, Instant endedAt) {
    this.married = married;
    this.picture = married.getPicture();
    this.startedAt = married.getHomePhotoSince();
    this.endedAt = endedAt;
  }
}
