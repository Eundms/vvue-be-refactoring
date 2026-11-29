package com.exciting.vvue.marriage;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor
class CoupleInvite {
  @Id private Long ownerId;
  @Column(nullable = false, unique = true, length = 64)
  private String tokenHash;
  private Instant expiresAt;

  CoupleInvite(Long ownerId, String tokenHash, Instant expiresAt) {
    this.ownerId = ownerId;
    this.tokenHash = tokenHash;
    this.expiresAt = expiresAt;
  }
}
