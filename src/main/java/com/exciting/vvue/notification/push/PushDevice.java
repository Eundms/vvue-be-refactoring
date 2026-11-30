package com.exciting.vvue.notification.push;

import jakarta.persistence.*;
import lombok.Getter;

@Getter
@Entity
@Table(indexes = @Index(columnList = "userId"))
public class PushDevice {
  @Id
  @Column(length = 64)
  private String id;

  @Column(nullable = false)
  private Long userId;

  @Column(nullable = false, length = 2048)
  private String endpoint;

  @Column(nullable = false, length = 100)
  private String publicKey;

  @Column(nullable = false, length = 32)
  private String auth;
}
