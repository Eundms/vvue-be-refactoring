package com.exciting.vvue.taste;

import com.exciting.vvue.notification.TasteNotifications;
import com.exciting.vvue.schedule.service.ScheduleTime;
import com.exciting.vvue.taste.TasteQuestion.Answer;
import com.exciting.vvue.taste.TasteQuestion.Kind;
import com.exciting.vvue.taste.TasteQuestion.Submission;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class TasteService {
  private final JdbcTemplate db;
  private final Clock clock;
  private final TasteCatalog catalog;
  private final TasteNotifications notifications;

  public record Person(long id, String nickname) {}
  public record Round(long id, long marriedId, String issuedAt, TasteQuestion question,
                      Person me, Person partner, boolean revealed, Answer myAnswer, Answer partnerAnswer) {}
  private record Couple(long id, Person me, Person partner) {}

  @Transactional(readOnly = true)
  public Optional<Round> current(long me) {
    return couple(me, false).flatMap(pair ->
        rounds(pair, "r.issued_at=(select max(issued_at) from taste_round where married_id=?)", pair.id)
            .stream().findFirst());
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Round open(long me, long roundId) {
    // Serialize the read receipt with a concurrent reveal so it can't consume a newer alert.
    var pair = couple(me, true).orElseThrow(TasteService::missing);
    var round = detail(pair, roundId);
    notifications.read(me, roundId);
    return round;
  }

  @Transactional(readOnly = true)
  public List<Round> notes(long me, String owner) {
    var pair = couple(me, false).orElseThrow(TasteService::missing);
    long author = switch (owner) {
      case "me" -> me;
      case "partner" -> pair.partner.id;
      default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    };
    return rounds(pair, """
        r.revealed_at is not null and exists (
          select 1 from taste_answer page
          where page.round_id=r.id and page.author_id=? and page.deleted_at is null)
        """, author);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Round submit(long me, long roundId, Submission input) {
    var pair = couple(me, true).orElseThrow(TasteService::missing);
    long version = lockRound(pair, roundId);
    var round = detail(pair, roundId);
    Answer answer = round.question.validate(input);
    if (answer.equals(round.myAnswer)) return round;
    if (round.revealed) throw new ResponseStatusException(HttpStatus.CONFLICT);

    long now = clock.millis();
    db.update("""
        insert into taste_answer(round_id,version_id,author_id,body,note,submitted_at,updated_at)
        values(?,?,?,?,?,?,?) on duplicate key update body=?,note=?,updated_at=?
        """, roundId, version, me, answer.body(), answer.note(), now, now, answer.body(), answer.note(), now);
    long answerId = db.queryForObject(
        "select id from taste_answer where round_id=? and author_id=?", Long.class, roundId, me);
    db.update("delete from taste_answer_item where answer_id=?", answerId);
    boolean ranked = round.question.answer().kind() == Kind.RANK;
    for (int i = 0; i < answer.choiceIds().size(); i++) {
      db.update("insert into taste_answer_item(answer_id,version_id,option_code,rank_no) values(?,?,?,?)",
          answerId, version, answer.choiceIds().get(i), ranked ? i + 1 : null);
    }

    int opened = db.update("""
        update taste_round r set revealed_at=? where r.id=? and r.revealed_at is null
        and exists (select 1 from taste_answer a where a.round_id=r.id and a.author_id=?)
        """, now, roundId, pair.partner.id);
    if (opened == 1) notifications.revealed(pair.partner.id, roundId, pair.me.nickname);
    return detail(pair, roundId);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Round delete(long me, long roundId) {
    var pair = couple(me, true).orElseThrow(TasteService::missing);
    lockRound(pair, roundId);
    var round = detail(pair, roundId);
    if (!round.revealed) throw new ResponseStatusException(HttpStatus.CONFLICT);
    if (round.myAnswer.deleted()) return round;
    db.update("""
        delete i from taste_answer_item i join taste_answer a on a.id=i.answer_id
        where a.round_id=? and a.author_id=?
        """, roundId, me);
    db.update("update taste_answer set body='',note='',deleted_at=? where round_id=? and author_id=?",
        clock.millis(), roundId, me);
    return detail(pair, roundId);
  }

  private Optional<Couple> couple(long me, boolean lock) {
    return db.query("""
        select m.id,f.id,f.nickname,s.id,s.nickname from married m
        join user f on f.id=m.first_id join user s on s.id=m.second_id
        where (m.first_id=? or m.second_id=?) and m.first_id<>m.second_id
        """ + (lock ? " for update of m" : ""), (r, i) -> {
          Person first = new Person(r.getLong(2), r.getString(3));
          Person second = new Person(r.getLong(4), r.getString(5));
          return first.id == me ? new Couple(r.getLong(1), first, second)
              : new Couple(r.getLong(1), second, first);
        }, me, me).stream().findFirst();
  }

  private long lockRound(Couple pair, long id) {
    return db.query("select version_id from taste_round where married_id=? and id=? for update",
        (r, i) -> r.getLong(1), pair.id, id).stream().findFirst().orElseThrow(TasteService::missing);
  }

  private Round detail(Couple pair, long id) {
    return rounds(pair, "r.id=?", id).stream().findFirst().orElseThrow(TasteService::missing);
  }

  private static ResponseStatusException missing() {
    return new ResponseStatusException(HttpStatus.NOT_FOUND);
  }

  private static final DateTimeFormatter ISSUED =
      DateTimeFormatter.ISO_LOCAL_DATE_TIME.withZone(ZoneId.of(ScheduleTime.ZONE));

  // Exclude even the existence of an unrevealed peer submission at the SQL boundary.
  // The book has at most 100 rounds. One ordered join assembles every answer without an N+1.
  private List<Round> rounds(Couple pair, String filter, long key) {
    return db.query("""
        select r.id,r.issued_at,r.version_id,r.revealed_at,
               a.author_id,a.body,a.note,a.deleted_at,i.option_code
        from taste_round r
        left join taste_answer a on a.round_id=r.id and (r.revealed_at is not null or a.author_id=?)
        left join taste_answer_item i on i.answer_id=a.id
        left join taste_option o on o.version_id=i.version_id and o.option_code=i.option_code
        where r.married_id=? and
        """ + filter + " order by r.issued_at desc,a.id,i.rank_no,o.display_order", r -> {
          record Page(long id, long issuedAt, long version, boolean revealed) {}
          var pages = new LinkedHashMap<Page, Map<Long, Answer>>();
          while (r.next()) {
            var page = new Page(r.getLong("id"), r.getLong("issued_at"), r.getLong("version_id"),
                r.getObject("revealed_at") != null);
            var answers = pages.computeIfAbsent(page, p -> new HashMap<>());
            Long author = r.getObject("author_id", Long.class);
            if (author == null) continue;
            if (!answers.containsKey(author)) {
              answers.put(author, r.getObject("deleted_at") != null ? Answer.removed()
                  : new Answer(new ArrayList<>(), r.getString("body"), r.getString("note"), false));
            }
            Answer answer = answers.get(author);
            if (!answer.deleted() && r.getString("option_code") != null)
              answer.choiceIds().add(r.getString("option_code"));
          }
          var result = new ArrayList<Round>();
          pages.forEach((page, answers) -> result.add(new Round(page.id, pair.id,
              ISSUED.format(Instant.ofEpochMilli(page.issuedAt)), catalog.question(page.version),
              pair.me, pair.partner, page.revealed, answers.get(pair.me.id), answers.get(pair.partner.id))));
          return result;
        }, pair.me.id, pair.id, key);
  }
}
