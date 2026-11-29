package com.exciting.vvue.marriage;

import com.exciting.vvue.auth.AuthContext;
import com.exciting.vvue.landing.LandingService;
import com.exciting.vvue.landing.model.LandingStatus;
import com.exciting.vvue.married.MarriedService;
import com.exciting.vvue.married.dto.req.MarriedCreateDto;
import com.exciting.vvue.user.model.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping("/invites")
@RequiredArgsConstructor
public class InviteController {
  private final InviteRepository invites;
  private final LandingService landing;
  private final MarriedService married;
  private final EntityManager em;
  private static final SecureRandom RANDOM = new SecureRandom();

  private boolean eligible(Long id) {
    return LandingStatus.from(landing.getAllRelatedInfo(id)) == LandingStatus.AUTHED;
  }

  @PostMapping
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public ResponseEntity<?> issue() {
    Long owner = AuthContext.getUserId();
    em.find(User.class, owner, LockModeType.PESSIMISTIC_WRITE);
    if (!eligible(owner)) return ResponseEntity.status(409).build();
    byte[] bytes = new byte[32];
    RANDOM.nextBytes(bytes);
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    invites.save(new CoupleInvite(owner, hash(token), Instant.now().plus(Duration.ofDays(7))));
    return ResponseEntity.ok(Map.of("token", token));
  }

  @DeleteMapping
  @Transactional
  public void cancel() {
    Long owner = AuthContext.getUserId();
    em.find(User.class, owner, LockModeType.PESSIMISTIC_WRITE);
    invites.deleteById(owner);
  }

  public record Invitation(String token) {}

  @PostMapping("/preview")
  public ResponseEntity<?> preview(@RequestBody Invitation request) {
    CoupleInvite invite = active(request);
    if (invite == null) return ResponseEntity.status(410).build();
    if (invite.getOwnerId().equals(AuthContext.getUserId())) return ResponseEntity.status(409).build();
    User owner = em.find(User.class, invite.getOwnerId());
    if (owner == null || !eligible(owner.getId())) return ResponseEntity.status(410).build();
    return ResponseEntity.ok(Map.of("nickname", owner.getNickname()));
  }

  @PostMapping("/accept")
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public ResponseEntity<?> accept(@RequestBody Invitation request) {
    CoupleInvite invite = active(request);
    if (invite == null) return ResponseEntity.status(410).build();
    Long owner = invite.getOwnerId();
    Long guest = AuthContext.getUserId();
    if (owner.equals(guest)) return ResponseEntity.status(409).build();
    // All issuers and acceptors serialize on user rows in a consistent order.
    em.find(User.class, Math.min(owner, guest), LockModeType.PESSIMISTIC_WRITE);
    em.find(User.class, Math.max(owner, guest), LockModeType.PESSIMISTIC_WRITE);
    em.clear();
    if (active(request) == null) return ResponseEntity.status(410).build();
    if (!eligible(owner) || !eligible(guest)) return ResponseEntity.status(409).build();
    married.createMarried(guest, MarriedCreateDto.builder().partnerId(owner).build());
    invites.deleteById(owner);
    invites.deleteById(guest);
    return ResponseEntity.noContent().build();
  }

  private CoupleInvite active(Invitation request) {
    if (request.token() == null || !request.token().matches("[A-Za-z0-9_-]{43}")) return null;
    return invites.findByTokenHash(hash(request.token()))
        .filter(invite -> invite.getExpiresAt().isAfter(Instant.now())).orElse(null);
  }

  private static String hash(String token) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
