package com.exciting.vvue.common.stream;

import org.junit.jupiter.api.Test;
import com.exciting.vvue.common.exception.VvueException;
import static org.assertj.core.api.Assertions.*;

class StreamCapacityTest {
  @Test void limitsAndDoubleRelease() {
    var pool = new StreamCapacity();
    Runnable first = pool.acquire(1L);
    for (int i=1;i<8;i++) pool.acquire(1L);
    assertThatThrownBy(() -> pool.acquire(1L)).isInstanceOf(VvueException.class);
    first.run();
    first.run();
    pool.acquire(1L);
    for (long account=2; account<=32; account++)
      for (int i=0;i<8;i++) pool.acquire(account);
    assertThatThrownBy(() -> pool.acquire(33L)).isInstanceOf(VvueException.class);
  }
}
