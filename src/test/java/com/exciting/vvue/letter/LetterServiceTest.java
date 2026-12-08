package com.exciting.vvue.letter;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.exciting.vvue.notification.repository.VvueNotificationRepositoryImpl;
import com.exciting.vvue.notification.service.NotificationServiceImpl;
import java.time.Clock;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.*;

@DataJpaTest(properties = {"spring.jpa.hibernate.ddl-auto=create", "spring.jpa.show-sql=false"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({LetterService.class, NotificationServiceImpl.class, VvueNotificationRepositoryImpl.class})
@Testcontainers
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class LetterServiceTest {
  @Container static final MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0.33");

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", mysql::getJdbcUrl);
    registry.add("spring.datasource.username", mysql::getUsername);
    registry.add("spring.datasource.password", mysql::getPassword);
  }

  @Autowired JdbcTemplate db;
  @Autowired LetterService letters;
  @MockitoBean Clock clock;

  @Test
  void deliveryAndArchive() throws Exception {
    long starts = ChristmasSeason.midnight(2026, 1),
        opens = ChristmasSeason.midnight(2026, 25),
        ends = ChristmasSeason.midnight(2026, 26);
    db.update("insert into user(id,nickname) values(1,'하늘'),(2,'바다'),(3,'새 상대')");
    db.update("insert into married(id,first_id,second_id) values(1,1,2)");
    db.update(
        "insert into event_campaign(id,code,theme_key) values(1,'christmas-letter','winter')");
    db.update("insert into event_banner(campaign_id,title) values(1,'크리스마스 편지')");
    db.update(
        "insert into"
            + " event_occurrence(id,campaign_id,reference_date,scope_id,banner_starts_at,banner_ends_at,submission_starts_at,submission_ends_at,opens_at)"
            + " values(1,1,'2026-12-25',0,?,?,?,?,?)",
        starts,
        ends,
        starts,
        opens,
        opens);
    db.update(
        "insert into push_device(id,user_id,endpoint,public_key,auth)"
            + " values('fake',2,'unused','unused','unused')");
    when(clock.millis()).thenReturn(starts - 1);
    assertThat(letters.banner(1)).isNull();
    assertThatThrownBy(() -> letters.send(1, 1, "첫눈")).isInstanceOf(ResponseStatusException.class);
    when(clock.millis()).thenReturn(starts);
    assertThat(letters.banner(1).canSend()).isTrue();
    long id;
    try (var pool = Executors.newFixedThreadPool(2)) {
      var a = pool.submit(() -> letters.send(1, 1, "첫눈"));
      var b = pool.submit(() -> letters.send(1, 1, "첫눈"));
      id = a.get(10, TimeUnit.SECONDS);
      assertThat(b.get(10, TimeUnit.SECONDS)).isEqualTo(id);
    }
    assertThat(count("vvue_notification")).isEqualTo(1);
    assertThat(count("push_delivery")).isEqualTo(1);
    assertThat(letters.detail(1, id).body()).isEqualTo("첫눈");
    assertThat(letters.list(2, "received", null).items().getFirst().body()).isNull();
    when(clock.millis()).thenReturn(opens - 1);
    assertThat(letters.detail(2, id).body()).isNull();
    assertThatThrownBy(() -> letters.open(2, id)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> letters.edit(2, id, "답장")).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> letters.edit(3, id, "변경")).isInstanceOf(ResponseStatusException.class);
    assertThat(letters.edit(1, id, "수정한 편지").body()).isEqualTo("수정한 편지");
    assertThat(letters.detail(2, id).body()).isNull();
    assertThat(count("vvue_notification")).isEqualTo(1);
    assertThat(count("push_delivery")).isEqualTo(1);
    when(clock.millis()).thenReturn(opens);
    assertThatThrownBy(() -> letters.edit(1, id, "늦은 수정"))
        .isInstanceOf(ResponseStatusException.class);
    assertThat(letters.send(1, 1, "수정한 편지")).isEqualTo(id);
    assertThatThrownBy(() -> letters.send(2, 1, "답장")).isInstanceOf(ResponseStatusException.class);
    assertThat(letters.summary(2).count()).isEqualTo(1);
    db.update("delete from married where id=1");
    db.update("insert into married(id,first_id,second_id) values(2,2,3)");
    assertThatThrownBy(() -> letters.detail(3, id)).isInstanceOf(ResponseStatusException.class);
    assertThat(letters.detail(2, id).state()).isEqualTo("READY");
    try (var readers = Executors.newFixedThreadPool(2)) {
      var first = readers.submit(() -> letters.open(2, id));
      var second = readers.submit(() -> letters.open(2, id));
      assertThat(first.get(10, TimeUnit.SECONDS).body()).isEqualTo("수정한 편지");
      assertThat(second.get(10, TimeUnit.SECONDS).body()).isEqualTo("수정한 편지");
    }
    when(clock.millis()).thenReturn(ends);
    assertThat(letters.banner(2)).isNull();
    assertThat(letters.open(2, id).body()).isEqualTo("수정한 편지");
    assertThat(
            db.queryForObject(
                "select first_opened_at from event_letter where id=?", Long.class, id))
        .isEqualTo(opens);
    assertThat(letters.summary(2).count()).isZero();
    when(clock.millis()).thenReturn(starts);
    db.update(
        "insert into notification_preferences(user_id,reminder_mask,letter_push)"
            + " values(2,130,false)");
    letters.send(3, 1, "새 편지");
    assertThat(count("vvue_notification")).isEqualTo(2);
    assertThat(count("push_delivery")).isEqualTo(1);
    db.update("update notification_preferences set letter_push=true where user_id=2");
    var seoulNow = java.time.LocalTime.now(ChristmasSeason.SEOUL);
    var hhmm = java.time.format.DateTimeFormatter.ofPattern("HH:mm");
    db.update(
        "update notification_preferences set quiet_start=?,quiet_end=? where user_id=2",
        seoulNow.minusHours(1).format(hhmm),
        seoulNow.plusHours(1).format(hhmm));
    db.update(
        "insert into"
            + " event_occurrence(id,campaign_id,reference_date,scope_id,banner_starts_at,banner_ends_at,submission_starts_at,submission_ends_at,opens_at)"
            + " values(2,1,'2026-12-26',2,?,?,?,?,?)",
        starts,
        ends,
        starts,
        opens,
        opens);
    letters.send(3, 2, "조용한 시간");
    assertThat(count("vvue_notification")).isEqualTo(3);
    assertThat(count("push_delivery")).isEqualTo(1);
  }

  @Test
  void sameTimestampDoesNotSkipLettersAcrossPages() {
    db.update("insert into event_campaign(id,code,theme_key) values(100,'pagination','winter')");
    db.update("insert into event_banner(campaign_id,title) values(100,'편지')");
    long sentAt = ChristmasSeason.midnight(2026, 1);
    for (int i = 0; i < 21; i++) {
      db.update(
          """
insert into event_occurrence(id,campaign_id,reference_date,scope_id,banner_starts_at,banner_ends_at,submission_starts_at,submission_ends_at,opens_at)
values(?,100,?,100,0,1,0,1,1)
""",
          100 + i,
          java.time.LocalDate.of(2026, 12, 1).plusDays(i));
      db.update(
          """
          insert into event_letter(occurrence_id,couple_id,sender_id,recipient_id,body,sent_at)
          values(?,100,101,102,'편지 본문',?)
          """,
          100 + i,
          sentAt);
    }
    var first = letters.list(102, "received", null);
    var second = letters.list(102, "received", first.nextCursor());
    assertThat(first.items()).hasSize(20);
    assertThat(second.items()).hasSize(1);
    assertThat(first.items().getLast().id()).isGreaterThan(second.items().getFirst().id());
    assertThat(second.nextCursor()).isNull();
    assertThat(letters.list(102, "sent", null).items()).isEmpty();
    assertThat(first.items()).allMatch(m -> m.body() == null);
  }

  @Test
  @Transactional
  void annualLettersStayWithTheirCoupleAndKeepTheirPromisedDate() {
    db.update("insert into user(id,nickname) values(40,'가'),(41,'나'),(42,'다'),(43,'라')");
    db.update(
        "insert into married(id,first_id,second_id,married_day)"
            + " values(40,40,41,'2020-12-25'),(42,42,43,'2021-06-10')");
    long start = ChristmasSeason.midnight(2027, 18);
    when(clock.millis()).thenReturn(start - 1);
    assertThat(letters.banners(40)).isEmpty();
    when(clock.millis()).thenReturn(start);
    long original = letters.banners(40).getFirst().occurrenceId();
    db.update("insert into event_campaign(id,code,theme_key) values(400,'overlap-test','winter')");
    db.update("insert into event_banner(campaign_id,title) values(400,'크리스마스 편지')");
    db.update(
        """
insert into event_occurrence(id,campaign_id,scope_id,reference_date,banner_starts_at,banner_ends_at,submission_starts_at,submission_ends_at,opens_at)
values(400,400,0,'2027-12-25',?,?,?,?,?)
""",
        start,
        start + 1000,
        start,
        start + 1000,
        start + 1000);
    assertThat(letters.banners(40))
        .extracting(LetterService.Banner::occurrenceId)
        .containsExactly(original, 400L);
    assertThat(letters.banner(40).occurrenceId()).isEqualTo(400);
    when(clock.millis()).thenReturn(start + 1000);
    assertThat(letters.banners(42)).isEmpty();
    assertThatThrownBy(() -> letters.send(42, original, "다른 커플"))
        .isInstanceOf(ResponseStatusException.class);
    db.update("update married set married_day='2020-12-24' where id=40");
    var current = letters.banners(41).getFirst();
    assertThat(current.occurrenceId()).isNotEqualTo(original);
    assertThatThrownBy(() -> letters.send(40, original, "이전 날짜"))
        .isInstanceOf(ResponseStatusException.class);
    long letter = letters.send(40, current.occurrenceId(), "함께한 하루");
    db.update("update married set married_day='2020-12-25' where id=40");
    assertThat(letters.banners(41))
        .extracting(LetterService.Banner::occurrenceId)
        .containsExactly(current.occurrenceId());
    assertThat(letters.detail(41, letter).body()).isNull();
    when(clock.millis()).thenReturn(ChristmasSeason.midnight(2027, 24));
    assertThat(letters.open(41, letter).body()).isEqualTo("함께한 하루");
    when(clock.millis()).thenReturn(ChristmasSeason.midnight(2027, 25));
    assertThat(letters.banners(41)).isEmpty();
    assertThat(letters.detail(41, letter).body()).isEqualTo("함께한 하루");
  }

  private int count(String table) {
    return db.queryForObject("select count(*) from " + table, Integer.class);
  }
}
