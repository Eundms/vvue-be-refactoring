package com.exciting.vvue.marriage;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor
class SavedInvite {
  @Id private String id;
  private Long guestId;
  private String tokenHash;
  private Instant expiresAt;

  SavedInvite(Long guestId, CoupleInvite invite) {
    this.guestId = guestId;
    this.tokenHash = invite.getTokenHash();
    this.expiresAt = invite.getExpiresAt();
    this.id = java.util.UUID.nameUUIDFromBytes((guestId + ":" + tokenHash)
        .getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
  }
}
