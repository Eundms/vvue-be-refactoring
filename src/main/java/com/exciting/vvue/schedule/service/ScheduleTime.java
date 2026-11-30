package com.exciting.vvue.schedule.service;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ScheduleTime {
  public static final String ZONE = "Asia/Seoul";

  @Bean
  Clock scheduleClock() {
    return Clock.system(ZoneId.of(ZONE));
  }
}
