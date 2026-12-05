package com.exciting.vvue.common.stream;

import com.exciting.vvue.common.exception.ErrorCode;
import com.exciting.vvue.common.exception.VvueException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.stereotype.Component;

@Component
public class StreamCapacity {
  private final Map<Long, Integer> counts = new HashMap<>();
  private int total;

  public synchronized Runnable acquire(Long user) {
    if (user == null) throw new VvueException(ErrorCode.UNAUTHORIZED_USER);
    int active = counts.getOrDefault(user, 0);
    if (active >= 8 || total >= 256) throw new VvueException(ErrorCode.STREAM_LIMIT, "동시 알림 연결 수를 초과했어요.");
    counts.put(user, active + 1);
    total++;
    var released = new AtomicBoolean();
    return () -> {
      if (released.compareAndSet(false, true)) release(user);
    };
  }

  private synchronized void release(long user) {
    counts.computeIfPresent(user, (id, count) -> count == 1 ? null : count - 1);
    total--;
  }
}
