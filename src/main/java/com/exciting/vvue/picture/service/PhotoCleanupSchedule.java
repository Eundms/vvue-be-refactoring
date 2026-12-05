package com.exciting.vvue.picture.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class PhotoCleanupSchedule {
  private final PhotoObjectCleanup cleanup;

  @Scheduled(initialDelay = 60000, fixedDelay = 60000)
  public void sweep() {
    for (String key : cleanup.due()) {
      try {
        cleanup.collect(key);
      } catch (RuntimeException failure) {
        log.warn("Photo cleanup deferred", failure);
      }
    }
  }
}
