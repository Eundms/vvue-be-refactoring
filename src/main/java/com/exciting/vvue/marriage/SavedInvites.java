package com.exciting.vvue.marriage;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface SavedInvites extends JpaRepository<SavedInvite, String> {
  Optional<SavedInvite> findByIdAndGuestId(String id, Long guestId);
  List<SavedInvite> findByGuestIdAndExpiresAtAfter(Long guestId, Instant now);
  void deleteByExpiresAtBefore(Instant now);
}
