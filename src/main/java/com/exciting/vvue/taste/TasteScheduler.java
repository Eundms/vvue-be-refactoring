package com.exciting.vvue.taste;

import com.exciting.vvue.notification.TasteNotifications;
import com.exciting.vvue.schedule.service.ScheduleTime;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Component
@RequiredArgsConstructor
class TasteScheduler {
  static final DayOfWeek DAY = DayOfWeek.FRIDAY;
  static final LocalTime TIME = LocalTime.of(19, 30);
  private final JdbcTemplate db;
  private final Clock clock;
  private final TransactionTemplate transactions;
  private final TasteCatalog catalog;
  private final TasteNotifications notifications;

  @Scheduled(cron = "0 30 19 * * FRI", zone = ScheduleTime.ZONE)
  public void publish() {
    var now = ZonedDateTime.now(clock.withZone(ZoneId.of(ScheduleTime.ZONE)));
    if (now.getDayOfWeek() != DAY || now.toLocalTime().isBefore(TIME)) return;
    long slot = now.with(TIME).toInstant().toEpochMilli();
    long lastId = db.queryForObject("select coalesce(max(id),0) from married", Long.class);
    long cursor = 0;
    while (cursor < lastId) {
      var couples = db.queryForList(
          "select id from married where id>? and id<=? order by id limit 200", Long.class, cursor, lastId);
      if (couples.isEmpty()) break;
      for (long couple : couples) {
        try {
          transactions.executeWithoutResult(tx -> issue(couple, slot));
        } catch (RuntimeException ex) {
          log.error("Failed to issue taste round for couple {} at {}", couple, slot, ex);
        }
      }
      cursor = couples.getLast();
    }
  }

  private record Recipients(long first, long second) {}

  private void issue(long couple, long slot) {
    var recipients = db.query("""
        select first_id,second_id from married where id=? and first_id<>second_id for update
        """, (r, i) -> new Recipients(r.getLong(1), r.getLong(2)), couple);
    if (recipients.isEmpty()) return;
    var pair = recipients.getFirst();

    // The couple lock serializes publishers on all replicas, including retries for the same slot.
    record Issue(long slot, String code) {}
    List<Issue> issued = db.query("""
        select issued_at,question_code from taste_round where married_id=? order by issued_at desc
        """, (r, i) -> new Issue(r.getLong(1), r.getString(2)), couple);
    if (!issued.isEmpty() && issued.getFirst().slot >= slot) return;
    var previous = new HashSet<String>();
    for (var issue : issued) previous.add(issue.code);
    catalog.next(previous).ifPresent(version -> {
      var question = catalog.question(version);
      db.update("insert into taste_round(married_id,question_code,version_id,issued_at) values(?,?,?,?)",
          couple, question.id(), version, slot);
      long id = db.queryForObject("select last_insert_id()", Long.class);
      notifications.issued(pair.first, id, question.prompt());
      notifications.issued(pair.second, id, question.prompt());
    });
  }
}
