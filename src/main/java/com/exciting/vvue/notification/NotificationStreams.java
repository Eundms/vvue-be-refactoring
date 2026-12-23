package com.exciting.vvue.notification;

import com.exciting.vvue.notification.repository.jpa.VvueNotificationJpaRepository;
import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
@RequiredArgsConstructor
public class NotificationStreams {
  private final VvueNotificationJpaRepository inbox;
  private final com.exciting.vvue.common.stream.StreamCapacity capacity;
  private final Set<Connection> connections = ConcurrentHashMap.newKeySet();

  private record Connection(long userId, SseEmitter emitter, Runnable release) {}

  public SseEmitter open(long userId) throws IOException {
    SseEmitter emitter = new SseEmitter(60_000L);
    Runnable release = capacity.acquire(userId);
    Connection connection = new Connection(userId, emitter, release);
    Runnable remove = () -> { connections.remove(connection); release.run(); };
    emitter.onCompletion(remove);
    emitter.onTimeout(() -> { remove.run(); emitter.complete(); });
    emitter.onError(e -> remove.run());
    connections.add(connection);
    try {
      send(connection, inbox.latestId(userId));
    } catch (IOException | RuntimeException failure) {
      remove.run();
      throw failure;
    }
    return emitter;
  }

  // Each pod reads the shared inbox only for users connected to that pod.
  @Scheduled(fixedDelay = 5000)
  public void refresh() {
    var latestByUser = new java.util.HashMap<Long, Long>();
    for (Connection connection : connections) {
      long latest = latestByUser.computeIfAbsent(connection.userId(), inbox::latestId);
      try {
        send(connection, latest);
      } catch (IOException | IllegalStateException error) {
        connections.remove(connection);
        // Servlet dispatch owns completion after a failed write.
        connection.release().run();
      }
    }
  }

  @org.springframework.transaction.event.TransactionalEventListener
  public void bucketChanged(com.exciting.vvue.bucket.BucketService.Changed change) {
    for (var c : connections) {
      if (c.userId() != change.first() && c.userId() != change.second()) continue;
      try {
        c.emitter().send(SseEmitter.event().name("bucket").data("changed"));
      } catch (IOException | IllegalStateException error) {
        connections.remove(c);
        c.release().run();
      }
    }
  }

  private void send(Connection connection, long latest) throws IOException {
    connection.emitter().send(SseEmitter.event().name("inbox").data(Long.toString(latest)));
  }
}
