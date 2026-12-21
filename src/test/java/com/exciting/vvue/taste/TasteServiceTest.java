package com.exciting.vvue.taste;

import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.exciting.vvue.auth.AuthContext;
import com.exciting.vvue.common.exception.handler.GlobalExceptionHandler;
import com.exciting.vvue.common.resolver.AuthenticatedUserArgumentResolver;
import com.exciting.vvue.notification.TasteNotifications;
import com.exciting.vvue.notification.repository.VvueNotificationRepositoryImpl;
import com.exciting.vvue.notification.service.NotificationServiceImpl;
import com.exciting.vvue.taste.TasteQuestion.Submission;
import java.time.*;
import java.util.List;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@DataJpaTest(properties = {"spring.jpa.hibernate.ddl-auto=create", "spring.jpa.show-sql=false"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({TasteService.class, TasteScheduler.class, TasteCatalog.class, TasteNotifications.class,
    NotificationServiceImpl.class, VvueNotificationRepositoryImpl.class})
@Testcontainers
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class TasteServiceTest {
  @Container static final MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0.33");

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", mysql::getJdbcUrl);
    registry.add("spring.datasource.username", mysql::getUsername);
    registry.add("spring.datasource.password", mysql::getPassword);
  }

  @Autowired JdbcTemplate db;
  @Autowired TasteCatalog catalog;
  @Autowired TasteScheduler scheduler;
  @Autowired TasteService service;
  @MockitoBean Clock clock;
  MockMvc mvc;

  @BeforeEach
  void setup() {
    db.update("delete from married");
    db.update("delete from vvue_notification");
    db.update("delete from user");
    db.update("insert into user(id,nickname) values(1,'바다'),(2,'구름'),(3,'별')");
    db.update("insert into married(id,first_id,second_id) values(1,1,2)");
    catalog.run(null);
    at("2026-12-25");
    mvc = MockMvcBuilders.standaloneSetup(new TasteController(service))
        .setControllerAdvice(new GlobalExceptionHandler(null))
        .setCustomArgumentResolvers(new AuthenticatedUserArgumentResolver()).build();
  }

  @AfterEach
  void logout() {
    AuthContext.clear();
  }

  void at(String date) {
    at(date, LocalTime.of(19, 30));
  }

  void at(String date, LocalTime time) {
    var zone = ZoneId.of("Asia/Seoul");
    var instant = LocalDate.parse(date).atTime(time).atZone(zone).toInstant();
    when(clock.withZone(zone)).thenReturn(Clock.fixed(instant, zone));
    when(clock.millis()).thenReturn(instant.toEpochMilli());
  }

  @Test
  void onlyFridayAt1930InSeoulIsScheduled() throws Exception {
    Scheduled schedule = TasteScheduler.class.getMethod("publish").getAnnotation(Scheduled.class);
    assertThat(schedule.zone()).isEqualTo("Asia/Seoul");
    var cron = CronExpression.parse(schedule.cron());
    var friday = cron.next(ZonedDateTime.parse("2026-12-21T00:00+09:00[Asia/Seoul]"));
    assertThat(friday.toInstant()).isEqualTo(Instant.parse("2026-12-25T10:30:00Z"));
    assertThat(cron.next(friday)).isEqualTo(friday.plusWeeks(1));
    at("2026-12-22");
    scheduler.publish();
    at("2026-12-25", LocalTime.of(19, 29, 59));
    scheduler.publish();
    assertThat(count("taste_round")).isZero();
    assertThat(count("vvue_notification")).isZero();
  }

  @Test
  void publishesOneSharedQuestionPerSlotPerCoupleEvenOnConcurrentRetries() throws Exception {
    assertThat(service.current(1)).isEmpty();
    try (var pool = Executors.newFixedThreadPool(2)) {
      var a = pool.submit(scheduler::publish);
      var b = pool.submit(scheduler::publish);
      a.get(10, TimeUnit.SECONDS);
      b.get(10, TimeUnit.SECONDS);
    }
    var one = service.current(1).orElseThrow();
    assertThat(service.current(2).orElseThrow().id()).isEqualTo(one.id());
    assertThat(one.question().id()).isEqualTo("Q114");
    assertThat(one.issuedAt()).isEqualTo("2026-12-25T19:30:00");
    assertThat(db.queryForList("select title from vvue_notification", String.class))
        .containsExactly("", "");
    assertThat(db.queryForList("select body from vvue_notification", String.class))
        .containsExactly(one.question().prompt(), one.question().prompt());
    assertThat(db.queryForList("select target_path from vvue_notification", String.class))
        .containsOnly("/taste-note/question/" + one.id());

    at("2026-12-25", LocalTime.of(20, 0));
    scheduler.publish();
    at("2026-12-29");
    scheduler.publish();
    assertThat(count("taste_round")).isOne();
    assertThat(count("vvue_notification")).isEqualTo(2);
    at("2027-01-01");
    db.update("insert into user(id,nickname) values(4,'산')");
    db.update("insert into married(id,first_id,second_id) values(2,3,4)");
    scheduler.publish();
    assertThat(service.current(1).orElseThrow().question().id()).isEqualTo("Q140");
    assertThat(service.current(3).orElseThrow().question().id()).isEqualTo("Q114");
    assertThat(service.open(2, one.id()).question()).isEqualTo(one.question());
    assertThat(count("taste_round")).isEqualTo(3);
  }

  @Test
  void httpHidesPeerSubmissionUntilRevealAndMarksOnlyOpenedAlertsRead() throws Exception {
    AuthContext.setUserId(3L);
    mvc.perform(get("/taste/rounds/current")).andExpect(status().isNoContent());
    scheduler.publish();
    long id = service.current(1).orElseThrow().id();
    String path = "/taste/rounds/" + id;
    mvc.perform(get(path)).andExpect(status().isNotFound());
    mvc.perform(get("/taste/notes?owner=partner")).andExpect(status().isNotFound());

    AuthContext.setUserId(1L);
    mvc.perform(get("/taste/rounds/current")).andExpect(status().isOk())
        .andExpect(header().string("Cache-Control", "private, no-store"))
        .andExpect(jsonPath("$.question.answer.kind").value("TEXT"))
        .andExpect(jsonPath("$.me.nickname").value("바다"));
    assertThat(unread()).containsExactlyInAnyOrder(1L, 2L);
    mvc.perform(get(path)).andExpect(status().isOk());
    assertThat(unread()).containsExactly(2L);
    mvc.perform(put(path + "/answers/me").contentType("application/json")
        .content("{\"choiceIds\":[],\"body\":\"  \",\"note\":\"\"}")).andExpect(status().isBadRequest());
    mvc.perform(put(path + "/answers/me").contentType("application/json")
        .content("{\"choiceIds\":[],\"body\":\"숨긴 답\",\"note\":\"\",\"authorId\":2,\"revealed\":true}"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.myAnswer.body").value("숨긴 답"))
        .andExpect(jsonPath("$.revealed").value(false));
    mvc.perform(delete(path + "/answers/me")).andExpect(status().isConflict());
    AuthContext.setUserId(2L);
    String hidden = mvc.perform(get(path)).andExpect(status().isOk())
        .andExpect(jsonPath("$.myAnswer").value(nullValue()))
        .andExpect(jsonPath("$.partnerAnswer").value(nullValue()))
        .andExpect(jsonPath("$.revealed").value(false)).andReturn().getResponse().getContentAsString();
    assertThat(hidden).doesNotContain("숨긴 답","submitted","updatedAt","authorId");
    for (String owner : List.of("me", "partner"))
      mvc.perform(get("/taste/notes?owner=" + owner)).andExpect(content().json("[]"));
    mvc.perform(get("/taste/notes?owner=3")).andExpect(status().isBadRequest());
    mvc.perform(put(path + "/answers/me").contentType("application/json")
        .content("{\"choiceIds\":[],\"body\":\"두 번째\",\"note\":\"\"}"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.partnerAnswer.body").value("숨긴 답"))
        .andExpect(jsonPath("$.revealed").value(true));
    assertThat(unread()).containsExactly(1L);
    assertThat(db.queryForObject("select body from vvue_notification where is_read=false", String.class))
        .contains("구름").doesNotContain("숨긴 답", "두 번째");
    mvc.perform(put(path + "/answers/me").contentType("application/json")
        .content("{\"choiceIds\":[],\"body\":\"수정\",\"note\":\"\"}")).andExpect(status().isConflict());
    mvc.perform(delete(path + "/answers/me")).andExpect(status().isOk())
        .andExpect(jsonPath("$.myAnswer.deleted").value(true))
        .andExpect(jsonPath("$.myAnswer.body").value(""))
        .andExpect(jsonPath("$.partnerAnswer.body").value("숨긴 답"));
  }

  @Test
  void longDisplayNameDoesNotRollBackTheSecondAnswer() {
    String name = "🌊".repeat(250);
    db.update("update user set nickname=? where id=2", name);
    scheduler.publish();
    long id = service.current(1).orElseThrow().id();
    service.submit(1, id, new Submission(List.of(), "첫 장", ""));
    assertThat(service.submit(2, id, new Submission(List.of(), "상대 첫 장", "")).revealed()).isTrue();
    assertThat(service.current(1).orElseThrow().partner().nickname()).isEqualTo(name);
    assertThat(db.queryForObject("""
        select body from vvue_notification where receiver_id=1 and notification_type='TASTE_REVEALED'
        """, String.class)).isEqualTo("🌊".repeat(31) + "…도 답했어요. 같이 볼까요?");
  }

  @Test
  void ranksAreReplacedAtomicallyAndNotesAreOnePagePerEligibleAuthor() {
    scheduler.publish();
    long first = service.current(1).orElseThrow().id();
    service.submit(1, first, new Submission(List.of(), "첫 장", ""));
    service.submit(2, first, new Submission(List.of(), "상대 첫 장", ""));
    at("2027-01-01");
    scheduler.publish();
    long multi = service.current(1).orElseThrow().id();
    var unordered = new Submission(List.of("Q140-C", "Q140-A"), "", "");
    assertThat(service.submit(1, multi, unordered).myAnswer().choiceIds()).containsExactly("Q140-A", "Q140-C");
    service.submit(2, multi, unordered);
    assertThat(service.submit(1, multi, new Submission(List.of("Q140-A", "Q140-C"), "", "")).revealed()).isTrue();
    assertThat(db.queryForObject("select count(*) from taste_answer_item where rank_no is null", Integer.class))
        .isEqualTo(4);
    at("2027-01-08");
    scheduler.publish();
    long id = service.current(1).orElseThrow().id();
    var a = new Submission(List.of("Q088-A", "Q088-B", "Q088-C"), "", "나");
    var b = new Submission(List.of("Q088-D", "Q088-C", "Q088-A"), "", "수정");
    assertThat(service.submit(1, id, a).revealed()).isFalse();
    assertThat(service.current(2).orElseThrow().partnerAnswer()).isNull();
    assertThat(service.submit(1, id, b).myAnswer().choiceIds()).isEqualTo(b.choiceIds());
    assertThat(service.open(1, id).myAnswer().choiceIds()).isEqualTo(b.choiceIds());
    assertThatThrownBy(() -> service.submit(1, id,
        new Submission(List.of("Q088-D","Q088-C","Q001-A"), "", "")))
        .isInstanceOf(ResponseStatusException.class);
    assertThat(service.submit(2, id, a).partnerAnswer().choiceIds()).isEqualTo(b.choiceIds());
    assertThat(service.notes(2, "partner")).extracting(TasteService.Round::id).containsExactly(id, multi, first);
    assertThat(service.delete(1, id).revealed()).isTrue();
    assertThat(service.delete(1, id).myAnswer()).isEqualTo(TasteQuestion.Answer.removed());
    assertThat(service.notes(2, "partner")).extracting(TasteService.Round::id).containsExactly(multi, first);
    assertThat(service.notes(2, "me").getFirst().myAnswer().choiceIds()).isEqualTo(a.choiceIds());
    assertThat(service.notes(1, "partner").getFirst().myAnswer()).isEqualTo(TasteQuestion.Answer.removed());
    assertThat(count("taste_answer_item")).isEqualTo(7);
    assertThat(db.queryForObject("select note from taste_answer where deleted_at is not null", String.class))
        .isEmpty();
    assertThatThrownBy(() -> service.submit(1, id, b)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void concurrentSubmissionAndRetriesProduceExactlyOneRevealThenUnlinkClosesAccess() throws Exception {
    scheduler.publish();
    long id = service.current(1).orElseThrow().id();
    var a = new Submission(List.of(), "첫째", "");
    var b = new Submission(List.of(), "둘째", "");
    try (var pool = Executors.newFixedThreadPool(2)) {
      var one = pool.submit(() -> service.submit(1, id, a));
      var two = pool.submit(() -> service.submit(2, id, b));
      assertThat(one.get(10, TimeUnit.SECONDS).revealed()).isNotEqualTo(two.get(10, TimeUnit.SECONDS).revealed());
    }
    assertThat(service.submit(1, id, a).partnerAnswer().body()).isEqualTo("둘째");
    assertThat(service.submit(2, id, b).partnerAnswer().body()).isEqualTo("첫째");
    assertThat(count("vvue_notification")).isEqualTo(3);
    assertThat(count("taste_answer")).isEqualTo(2);

    db.update("delete from married where id=1");
    db.update("insert into married(id,first_id,second_id) values(2,1,3)");
    for (long viewer : List.of(1L, 2L, 3L)) {
      assertThat(service.current(viewer)).isEmpty();
      assertThatThrownBy(() -> service.open(viewer, id)).isInstanceOf(ResponseStatusException.class);
      assertThatThrownBy(() -> service.submit(viewer, id, a)).isInstanceOf(ResponseStatusException.class);
      assertThatThrownBy(() -> service.delete(viewer, id)).isInstanceOf(ResponseStatusException.class);
    }
    assertThat(service.notes(1, "partner")).isEmpty();
    assertThat(service.notes(3, "me")).isEmpty();
    assertThat(count("taste_answer")).isZero();
  }

  @Test
  void anOldEditionKeepsItsOwnWordingAndDoesNotTriggerReissueAfterAnUpgrade() {
    db.update("""
        insert into taste_question_version
          (question_code,revision,topic,prompt,note_title,kind,min_picks,max_picks,allow_custom,body_max,note_max)
        values('Q114',1,'TASTE','예전 질문','예전 제목','SINGLE',1,1,true,40,80)
        """);
    long version = db.queryForObject(
        "select id from taste_question_version where question_code='Q114' and revision=1", Long.class);
    db.update("""
        insert into taste_option(version_id,option_code,label,emoji,display_order)
        values(?,'Q114-A','옛 보기','🍯',1)
        """, version);
    db.update("""
        insert into taste_round(married_id,question_code,version_id,issued_at) values(1,'Q114',?,1)
        """, version);
    var old = service.current(1).orElseThrow();
    service.submit(1, old.id(), new Submission(List.of("Q114-A"), "", "그대로"));
    service.submit(2, old.id(), new Submission(List.of(), "직접 쓰기", ""));
    catalog.run(null);
    scheduler.publish();
    assertThat(service.current(1).orElseThrow().question().id()).isEqualTo("Q140");
    var page = service.notes(2, "partner").getFirst();
    assertThat(page.question().prompt()).isEqualTo("예전 질문");
    assertThat(page.question().choices().getFirst().text()).isEqualTo("옛 보기");
    assertThat(page.partnerAnswer().choiceIds()).containsExactly("Q114-A");
    assertThat(page.myAnswer().body()).isEqualTo("직접 쓰기");
  }

  private List<Long> unread() {
    return db.queryForList("select receiver_id from vvue_notification where is_read=false", Long.class);
  }

  private int count(String table) {
    return db.queryForObject("select count(*) from " + table, Integer.class);
  }
}
