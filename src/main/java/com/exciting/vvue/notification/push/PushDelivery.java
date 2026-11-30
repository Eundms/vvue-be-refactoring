package com.exciting.vvue.notification.push;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(indexes = @Index(columnList = "availableAt"))
class PushDelivery {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(optional = false)
  @JoinColumn(name = "device_id")
  @OnDelete(action = OnDeleteAction.CASCADE)
  private PushDevice device;

  @Column(nullable = false)
  private Long notificationId;

  private int attempts;

  @Column(nullable = false)
  private LocalDateTime availableAt;
}
