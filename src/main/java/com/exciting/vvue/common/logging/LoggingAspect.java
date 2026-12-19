package com.exciting.vvue.common.logging;

import com.exciting.vvue.common.exception.ErrorCode;
import com.exciting.vvue.common.exception.VvueException;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.util.UUID;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.event.Level;
import org.springframework.scheduling.annotation.Scheduled;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Aspect
@Component("metricsLoggingAspect")
public class LoggingAspect {

  private static final Logger logger = LoggerFactory.getLogger(LoggingAspect.class);
  private static final ThreadLocal<String> requestIdThreadLocal = new ThreadLocal<>();
  private static final ThreadLocal<Integer> callDepthThreadLocal = ThreadLocal.withInitial(() -> 0);
  private final MeterRegistry meterRegistry;
  public LoggingAspect(MeterRegistry meterRegistry) {
    this.meterRegistry = meterRegistry;
  }

  @Pointcut("within(com.exciting.vvue..*) && within(@org.springframework.web.bind.annotation.RestController *)")
  public void controllerMethods() {
  }

  @Pointcut("within(com.exciting.vvue..*) && within(@org.springframework.stereotype.Service *)")
  public void serviceMethods() {
  }

  @Pointcut("within(com.exciting.vvue..*) && within(@org.springframework.stereotype.Repository *)")
  public void repositoryMethods() {
  }

  @Around("controllerMethods() || serviceMethods() || repositoryMethods()")
  public Object logAround(ProceedingJoinPoint proceedingJoinPoint) throws Throwable {
    // 요청 ID 초기화
    if (requestIdThreadLocal.get() == null) {
      requestIdThreadLocal.set(UUID.randomUUID().toString());
    }

    int callDepth = callDepthThreadLocal.get();
    callDepthThreadLocal.set(callDepth + 1);

    String requestId = requestIdThreadLocal.get();
    String pointcutName = resolvePointcutName(proceedingJoinPoint);

    String methodName = proceedingJoinPoint.getSignature().toShortString();
    Timer timer = meterRegistry.timer("method_execution_time", "method", methodName, "type",
        pointcutName);
    Counter errorCounter = meterRegistry.counter("method_execution_error", "method", methodName,
        "type", pointcutName);

    long startTime = System.nanoTime();

    Level level = proceedingJoinPoint.getSignature() instanceof MethodSignature method
        && (method.getMethod().isAnnotationPresent(Scheduled.class)
            || method.getMethod().isAnnotationPresent(BackgroundPoll.class))
        ? Level.DEBUG : Level.INFO;
    logger.atLevel(level).log("[{}] {} started", requestId, methodName);
    try {
      return proceedingJoinPoint.proceed();
    } catch (Throwable throwable) {
      if (throwable instanceof org.springframework.web.context.request.async.AsyncRequestNotUsableException) {
        meterRegistry.counter("http_response_unusable", "method", methodName).increment();
        throw throwable;
      }
      if (callDepth == 0 && throwable instanceof VvueException error
          && error.getErrorCode() == ErrorCode.PLACE_REQUIRED) {
        meterRegistry.counter("vvue_place_required", "method", methodName).increment();
      }
      errorCounter.increment();
      logger.error("[{}] {} threw exception: {}", requestId, methodName, throwable.getMessage());
      throw throwable;
    } finally {
      timer.record(System.nanoTime() - startTime, java.util.concurrent.TimeUnit.NANOSECONDS);
      callDepthThreadLocal.set(callDepthThreadLocal.get() - 1);

      if (callDepthThreadLocal.get() == 0) {
        requestIdThreadLocal.remove();
        callDepthThreadLocal.remove();
      }

      long duration = (System.nanoTime() - startTime) / 1_000_000; // 밀리초
      logger.atLevel(level).log("[{}] {} completed in {} ms", requestId, methodName, duration);
    }
  }

  private String resolvePointcutName(ProceedingJoinPoint proceedingJoinPoint) {
    Class<?> clazz = proceedingJoinPoint.getSignature().getDeclaringType();
    Class<?> superClass = clazz.getSuperclass();

    if (clazz.isAnnotationPresent(org.springframework.web.bind.annotation.RestController.class)
        || (superClass != null && superClass.isAnnotationPresent(
        org.springframework.web.bind.annotation.RestController.class))) {
      return "controller";
    }

    if (clazz.isAnnotationPresent(org.springframework.stereotype.Service.class)
        || (superClass != null && superClass.isAnnotationPresent(
        org.springframework.stereotype.Service.class))) {
      return "service";
    }

    if (clazz.isAnnotationPresent(org.springframework.stereotype.Repository.class)
        || (superClass != null && superClass.isAnnotationPresent(
        org.springframework.stereotype.Repository.class))) {
      return "repository";
    }

    return "unknown";
  }
}
