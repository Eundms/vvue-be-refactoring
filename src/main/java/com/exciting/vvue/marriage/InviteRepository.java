package com.exciting.vvue.marriage;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface InviteRepository extends JpaRepository<CoupleInvite, Long> {
  Optional<CoupleInvite> findByTokenHash(String hash);
}
