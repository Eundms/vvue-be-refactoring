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
  private final SavedInvites saved;
  private final CancelledInvites cancelled;
  private final InviteStreams streams;
  private final org.springframework.context.ApplicationEventPublisher events;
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
    invites.findById(owner).ifPresent(this::markCancelled);
    invites.save(new CoupleInvite(owner, hash(token), Instant.now().plus(Duration.ofDays(7))));
    return ResponseEntity.ok(Map.of("token", token));
  }

  @DeleteMapping
  @Transactional
  public void cancel() {
    Long owner = AuthContext.getUserId();
    em.find(User.class, owner, LockModeType.PESSIMISTIC_WRITE);
    invites.findById(owner).ifPresent(this::markCancelled);
    invites.deleteById(owner);
  }

  private void markCancelled(CoupleInvite invite) {
    cancelled.save(new CancelledInvite(invite));
    events.publishEvent(new InviteStreams.Changed(invite.getTokenHash()));
  }

  public record Invitation(String token, String savedId) {}

  @PostMapping("/defer")
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public ResponseEntity<?> defer(@RequestBody Invitation request) {
    Long guest = AuthContext.getUserId();
    CoupleInvite invite = active(request);
    if (invite == null) return unavailable(request);
    if (invite.getOwnerId().equals(guest)) return ResponseEntity.status(409).build();
    em.find(User.class, Math.min(invite.getOwnerId(), guest), LockModeType.PESSIMISTIC_WRITE);
    em.find(User.class, Math.max(invite.getOwnerId(), guest), LockModeType.PESSIMISTIC_WRITE);
    em.clear();
    invite = active(request);
    if (invite == null) return unavailable(request);
    if (!eligible(guest) || !eligible(invite.getOwnerId())) return ResponseEntity.status(409).build();
    saved.save(new SavedInvite(guest, invite));
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/saved")
  public java.util.List<Map<String,String>> saved() {
    return saved.findByGuestIdAndExpiresAtAfter(AuthContext.getUserId(), Instant.now()).stream()
        .flatMap(item -> invites.findByTokenHash(item.getTokenHash()).stream()
            .map(invite -> Map.of("id", item.getId(), "watch", invite.getTokenHash(),
                "nickname", em.find(User.class, invite.getOwnerId()).getNickname())))
        .toList();
  }

  @GetMapping(value = "/watch/{hash:[a-f0-9]{64}}", produces = "text/event-stream")
  public org.springframework.web.servlet.mvc.method.annotation.SseEmitter watch(@PathVariable String hash) {
    return streams.open(hash);
  }

  @PostMapping("/preview")
  public ResponseEntity<?> preview(@RequestBody Invitation request) {
    CoupleInvite invite = active(request);
    if (invite == null) return unavailable(request);
    if (invite.getOwnerId().equals(AuthContext.getUserId())) return ResponseEntity.status(409).build();
    User owner = em.find(User.class, invite.getOwnerId());
    if (owner == null || !eligible(owner.getId())) return ResponseEntity.status(410).build();
    return ResponseEntity.ok(Map.of("nickname", owner.getNickname(), "watch", invite.getTokenHash()));
  }

  @PostMapping("/accept")
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public ResponseEntity<?> accept(@RequestBody Invitation request) {
    CoupleInvite invite = active(request);
    if (invite == null) return unavailable(request);
    Long owner = invite.getOwnerId();
    Long guest = AuthContext.getUserId();
    if (owner.equals(guest)) return ResponseEntity.status(409).build();
    // All issuers and acceptors serialize on user rows in a consistent order.
    em.find(User.class, Math.min(owner, guest), LockModeType.PESSIMISTIC_WRITE);
    em.find(User.class, Math.max(owner, guest), LockModeType.PESSIMISTIC_WRITE);
    em.clear();
    if (active(request) == null) return unavailable(request);
    if (!eligible(owner) || !eligible(guest)) return ResponseEntity.status(409).build();
    married.createMarried(guest, MarriedCreateDto.builder().partnerId(owner).build());
    invites.deleteById(owner);
    invites.findById(guest).ifPresent(i -> events.publishEvent(new InviteStreams.Changed(i.getTokenHash())));
    invites.deleteById(guest);
    events.publishEvent(new InviteStreams.Changed(invite.getTokenHash()));
    return ResponseEntity.noContent().build();
  }

  private CoupleInvite active(Invitation request) {
    return invites.findByTokenHash(reference(request))
        .filter(invite -> invite.getExpiresAt().isAfter(Instant.now())).orElse(null);
  }

  private String reference(Invitation request) {
    if (request.savedId() != null)
      return saved.findByIdAndGuestId(request.savedId(), AuthContext.getUserId())
          .map(SavedInvite::getTokenHash).orElse("");
    return request.token() != null && request.token().matches("[A-Za-z0-9_-]{43}") ? hash(request.token()) : "";
  }

  private ResponseEntity<?> unavailable(Invitation request) {
    String state = cancelled.existsById(reference(request)) ? "cancelled" : "closed";
    return ResponseEntity.status(410).body(Map.of("state", state));
  }

  private static String hash(String token) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
