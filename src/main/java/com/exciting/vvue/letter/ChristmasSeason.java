package com.exciting.vvue.letter;

import java.time.*;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
class ChristmasSeason implements ApplicationRunner {
  static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
  private final Clock clock;
  private final JdbcTemplate db;

  static long midnight(int year, int day) {
    return LocalDate.of(year, 12, day).atStartOfDay(SEOUL).toInstant().toEpochMilli();
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    ensureSeasons();
  }

  @org.springframework.scheduling.annotation.Scheduled(cron = "0 5 0 1 1 *", zone = "Asia/Seoul")
  @Transactional
  public void ensureSeasons() {
    db.update(
        "insert into event_campaign(code,theme_key) values('christmas-letter','winter') on"
            + " duplicate key update code=values(code)");
    long campaign =
        db.queryForObject(
            "select id from event_campaign where code='christmas-letter'", Long.class);
    db.update(
        "insert into event_banner(campaign_id,title) values(?,'크리스마스 편지') on duplicate key update"
            + " campaign_id=values(campaign_id)",
        campaign);
    int year = LocalDate.now(clock.withZone(SEOUL)).getYear();
    for (int y = year; y <= year + 1; y++) {
      db.update(
          """
insert into event_occurrence(campaign_id,reference_date,scope_id,banner_starts_at,banner_ends_at,
  submission_starts_at,submission_ends_at,opens_at) values(?,?,0,?,?,?,?,?)
on duplicate key update campaign_id=values(campaign_id)
""",
          campaign,
          LocalDate.of(y, 12, 25),
          midnight(y, 1),
          midnight(y, 26),
          midnight(y, 1),
          midnight(y, 25),
          midnight(y, 25));
    }
  }
}
