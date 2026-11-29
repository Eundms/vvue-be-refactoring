package com.exciting.vvue.marriage;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.repository.JpaRepository;

@Entity
@Getter
@NoArgsConstructor
class CancelledInvite {
  @Id private String tokenHash;
  private Instant expiresAt;

  CancelledInvite(CoupleInvite invite) {
    tokenHash = invite.getTokenHash();
    expiresAt = invite.getExpiresAt();
  }
}

interface CancelledInvites extends JpaRepository<CancelledInvite, String> {
  void deleteByExpiresAtBefore(Instant now);
}
