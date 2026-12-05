package com.exciting.vvue.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

@Configuration
@EnableJpaAuditing(dateTimeProviderRef = "auditClock")
public class JpaAuditingConfig {
  @org.springframework.context.annotation.Bean
  org.springframework.data.auditing.DateTimeProvider auditClock() {
    return () -> java.util.Optional.of(java.time.Instant.now());
  }

}
