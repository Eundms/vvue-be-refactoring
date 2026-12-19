package com.exciting.vvue.marriage;

import java.io.IOException;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
@RequiredArgsConstructor
class InviteStreams {
  record Changed(String hash) {}
  private record Watch(String hash, SseEmitter emitter, Runnable release) {}
  private final com.exciting.vvue.common.stream.StreamCapacity capacity;
  private final Set<Watch> watches = ConcurrentHashMap.newKeySet();
  private final InviteRepository invites;
  private final SavedInvites saved;
  private final CancelledInvites cancelled;

  SseEmitter open(String hash) {
    var emitter = new SseEmitter(60000L);
    Runnable release = capacity.acquire(com.exciting.vvue.auth.AuthContext.getUserId());
    var watch = new Watch(hash, emitter, release);
    Runnable remove = () -> { watches.remove(watch); release.run(); };
    emitter.onCompletion(remove);
    emitter.onTimeout(() -> { remove.run(); emitter.complete(); });
    emitter.onError(e -> remove.run());
    watches.add(watch);
    try {
      update(watch);
    } catch (RuntimeException failure) {
      remove.run();
      throw failure;
    }
    return emitter;
  }

  @TransactionalEventListener
  public void changed(Changed event) {
    watches.stream().filter(w -> w.hash().equals(event.hash())).forEach(this::update);
  }

  // Also catch expiry and changes committed on a different API pod.
  @Scheduled(fixedDelay = 5000)
  public void refresh() { watches.forEach(this::update); }

  @Scheduled(fixedDelay = 3600000)
  @Transactional
  public void prune() {
    saved.deleteByExpiresAtBefore(Instant.now());
    cancelled.deleteByExpiresAtBefore(Instant.now());
  }

  private void update(Watch watch) {
    boolean active = invites.findByTokenHash(watch.hash())
        .filter(i -> i.getExpiresAt().isAfter(Instant.now())).isPresent();
    String state = active ? "active" : cancelled.existsById(watch.hash()) ? "cancelled" : "closed";
    try {
      watch.emitter().send(SseEmitter.event().name("invite").data(state));
      if (!active) watch.emitter().complete();
    } catch (IOException | IllegalStateException e) {
      watches.remove(watch);
      // Servlet dispatch owns completion after a failed write.
      watch.release().run();
    }
  }
}
