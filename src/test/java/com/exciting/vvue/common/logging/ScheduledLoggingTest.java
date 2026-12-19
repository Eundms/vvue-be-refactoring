package com.exciting.vvue.common.logging;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import static org.assertj.core.api.Assertions.*;

@ExtendWith(OutputCaptureExtension.class)
class ScheduledLoggingTest {
  @Service
  static class Worker {
    @Scheduled(fixedDelay = 5000) public void poll() {}
    @Scheduled(fixedDelay = 5000) public void fail() { throw new IllegalStateException("offline"); }
    public void regular() {}
  }

  @Test void onlyRoutinePollsAreQuiet(CapturedOutput output) {
    var registry = new SimpleMeterRegistry();
    var factory = new AspectJProxyFactory(new Worker());
    factory.addAspect(new LoggingAspect(registry));
    Worker worker = factory.getProxy();
    worker.poll();
    worker.regular();
    assertThatThrownBy(worker::fail).isInstanceOf(IllegalStateException.class);
    assertThat(output.getAll()).doesNotContain("poll() started","poll() completed")
        .contains("regular() started","threw exception");
    assertThat(registry.get("method_execution_time").timers()).hasSize(3);
  }
}
