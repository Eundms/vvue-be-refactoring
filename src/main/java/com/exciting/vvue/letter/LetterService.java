package com.exciting.vvue.letter;

import com.exciting.vvue.notification.NotificationService;
import com.exciting.vvue.notification.model.EventType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.*;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class LetterService {
  private final JdbcTemplate db;
  private final Clock clock;
  private final NotificationService notifications;

  public record Envelope(
      long id,
      String title,
      String peer,
      Instant sentAt,
      Instant opensAt,
      String state,
      String body) {}

  public record Page(List<Envelope> items, String nextCursor) {}

  public record Summary(int count, Long nextChangeAt) {}

  public record Banner(
      long occurrenceId,
      String title,
      boolean canSend,
      Long receivedId,
      Long sentId,
      long nextChangeAt,
      Instant opensAt,
      String campaignCode) {}

  private record Pair(long id, long peer, String mine, String theirs) {}

  private static final String SELECT =
      """
      select l.id,l.sender_id,l.sender_name,l.recipient_name,l.sent_at,l.first_opened_at,
             o.opens_at,b.title
      from event_letter l join event_occurrence o on o.id=l.occurrence_id
      join event_banner b on b.campaign_id=o.campaign_id
      """;

  private static ResponseStatusException missing() {
    return new ResponseStatusException(HttpStatus.NOT_FOUND);
  }

  private Envelope envelope(ResultSet r, long viewer, String body) throws SQLException {
    boolean sent = r.getLong("sender_id") == viewer;
    long opens = r.getLong("opens_at");
    String state =
        sent
            ? "SENT"
            : r.getObject("first_opened_at") != null
                ? "READ"
                : clock.millis() >= opens ? "READY" : "LOCKED";
    return new Envelope(
        r.getLong("id"),
        r.getString("title"),
        r.getString(sent ? "recipient_name" : "sender_name"),
        Instant.ofEpochMilli(r.getLong("sent_at")),
        Instant.ofEpochMilli(opens),
        state,
        body);
  }

  Summary summary(long me) {
    long now = clock.millis();
    return db.queryForObject(
        """
select count(case when o.opens_at<=? then 1 end),min(case when o.opens_at>? then o.opens_at end)
from event_letter l join event_occurrence o on o.id=l.occurrence_id
where recipient_id=? and first_opened_at is null
""",
        (r, i) -> new Summary(r.getInt(1), r.getObject(2, Long.class)),
        now,
        now,
        me);
  }

  Page list(long me, String box, String cursor) {
    String owner =
        switch (box) {
          case "received" -> "recipient_id";
          case "sent" -> "sender_id";
          default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        };
    long time = Long.MAX_VALUE, id = Long.MAX_VALUE;
    if (cursor != null) {
      if (!cursor.matches("[0-9]{1,18}_[0-9]{1,18}"))
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
      var parts = cursor.split("_");
      time = Long.parseLong(parts[0]);
      id = Long.parseLong(parts[1]);
    }
    var rows =
        db.query(
            SELECT
                + " where l."
                + owner
                + "=? and (l.sent_at,l.id)<(?,?) order by l.sent_at desc,l.id desc limit 21",
            (r, i) -> envelope(r, me, null),
            me,
            time,
            id);
    if (rows.size() <= 20) return new Page(rows, null);
    var last = rows.get(19);
    return new Page(rows.subList(0, 20), last.sentAt.toEpochMilli() + "_" + last.id);
  }

  Envelope detail(long me, long id) {
    return db
        .query(
            SELECT.replace(
                    "select l.id",
                    "select case when l.sender_id=? or l.first_opened_at is not null then l.body"
                        + " end as visible_body,l.id")
                + " where l.id=? and (l.sender_id=? or l.recipient_id=?)",
            (r, i) -> envelope(r, me, r.getString("visible_body")),
            me,
            id,
            me,
            me)
        .stream()
        .findFirst()
        .orElseThrow(LetterService::missing);
  }

  @Transactional
  public Envelope open(long me, long id) {
    long now = clock.millis();
    db.update(
        """
        update event_letter l join event_occurrence o on o.id=l.occurrence_id
        set l.first_opened_at=coalesce(l.first_opened_at,?)
        where l.id=? and l.recipient_id=? and o.opens_at<=?
        """,
        now,
        id,
        me,
        now);
    var letter = detail(me, id);
    if (letter.state.equals("SENT")) throw missing();
    if (!letter.state.equals("READ")) throw new ResponseStatusException(HttpStatus.CONFLICT);
    return letter;
  }

  // Older clients render this endpoint as Christmas regardless of the campaign title.
  Banner banner(long me) {
    return activeBanners(me, false).stream().findFirst().orElse(null);
  }

  @Transactional
  public List<Banner> banners(long me) {
    db.query(
        "select id,married_day from married where first_id=? or second_id=? for update",
        (org.springframework.jdbc.core.RowCallbackHandler)
            row -> ensureAnniversary(row.getLong(1), row.getObject(2, LocalDate.class)),
        me,
        me);
    return activeBanners(me, true);
  }

  private void ensureAnniversary(long couple, LocalDate wedding) {
    LocalDate today =
        Instant.ofEpochMilli(clock.millis()).atZone(ChristmasSeason.SEOUL).toLocalDate();
    // A January anniversary can enter its writing window in December.
    for (LocalDate date = today; !date.isAfter(today.plusDays(7)); date = date.plusDays(1)) {
      if (wedding == null
          || !date.isAfter(wedding)
          || !MonthDay.from(date).equals(MonthDay.from(wedding))) continue;
      if (Boolean.TRUE.equals(
          db.queryForObject(
              """
select exists(select 1 from event_occurrence o join event_campaign c on c.id=o.campaign_id
where c.code='anniversary-letter' and o.scope_id=? and year(o.reference_date)=?
and (o.reference_date=? or exists(select 1 from event_letter l where l.occurrence_id=o.id)))
""",
              Boolean.class,
              couple,
              date.getYear(),
              date))) return;
      db.update(
          "insert into event_campaign(code,theme_key) values('anniversary-letter','anniversary') on"
              + " duplicate key update code=values(code)");
      long campaign =
          db.queryForObject(
              "select id from event_campaign where code='anniversary-letter'", Long.class);
      db.update(
          "insert into event_banner(campaign_id,title) values(?,'우리 기념일 편지') on duplicate key"
              + " update campaign_id=values(campaign_id)",
          campaign);
      long start = midnight(date.minusDays(7)),
          open = midnight(date),
          end = midnight(date.plusDays(1));
      db.update(
          """
insert into event_occurrence(campaign_id,reference_date,scope_id,banner_starts_at,banner_ends_at,submission_starts_at,submission_ends_at,opens_at)
values(?,?,?,?,?,?,?,?)
""",
          campaign,
          date,
          couple,
          start,
          end,
          start,
          open,
          open);
      return;
    }
  }

  private static long midnight(LocalDate date) {
    return date.atStartOfDay(ChristmasSeason.SEOUL).toInstant().toEpochMilli();
  }

  // Once either partner sends, that year's date belongs to their envelopes.
  private static final String ELIGIBLE =
      """
      (c.code <> 'anniversary-letter' or
        exists(select 1 from event_letter l where l.occurrence_id=o.id) or
        (o.reference_date > m.married_day and month(o.reference_date)=month(m.married_day)
        and day(o.reference_date)=day(m.married_day) and not exists(
          select 1 from event_occurrence old join event_letter l on l.occurrence_id=old.id
          where old.scope_id=o.scope_id and old.campaign_id=o.campaign_id
          and year(old.reference_date)=year(o.reference_date))))
      """;

  private List<Banner> activeBanners(long me, boolean includeAnniversary) {
    long now = clock.millis();
    return db.query(
        """
select o.id,b.title,o.submission_starts_at,o.submission_ends_at,o.banner_ends_at,
  (select id from event_letter where occurrence_id=o.id and couple_id=m.id and recipient_id=?) received,
  (select id from event_letter where occurrence_id=o.id and couple_id=m.id and sender_id=?) sent,o.opens_at,c.code
from married m join event_occurrence o on o.scope_id in (0,m.id)
join event_banner b on b.campaign_id=o.campaign_id
join event_campaign c on c.id=o.campaign_id
where (m.first_id=? or m.second_id=?) and o.banner_starts_at<=? and ?<o.banner_ends_at
and (? or o.scope_id=0) and
"""
            + ELIGIBLE
            + " order by o.scope_id desc,o.id desc",
        (r, i) -> {
          long starts = r.getLong(3), ends = r.getLong(4), hide = r.getLong(5);
          return new Banner(
              r.getLong(1),
              r.getString(2),
              r.getObject(7) == null && now >= starts && now < ends,
              r.getObject(6, Long.class),
              r.getObject(7, Long.class),
              now < starts ? starts : now < ends ? ends : hide,
              Instant.ofEpochMilli(r.getLong(8)),
              r.getString(9));
        },
        me,
        me,
        me,
        me,
        now,
        now,
        includeAnniversary);
  }

  private static void validateBody(String text) {
    if (text == null || text.isBlank() || text.length() > 2000)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  }

  @Transactional
  public Envelope edit(long me, long id, String text) {
    validateBody(text);
    long opensAt =
        db
            .query(
                """
select o.opens_at from event_letter l join event_occurrence o on o.id=l.occurrence_id
where l.id=? and l.sender_id=? for update
""",
                (row, index) -> row.getLong(1),
                id,
                me)
            .stream()
            .findFirst()
            .orElseThrow(LetterService::missing);
    if (clock.millis() >= opensAt) throw new ResponseStatusException(HttpStatus.CONFLICT);
    db.update("update event_letter set body=? where id=?", text, id);
    return detail(me, id);
  }

  @Transactional
  public long send(long me, long occurrence, String text) {
    validateBody(text);
    // Serialize submissions for this couple, including retries and concurrent unlink.
    var pair =
        db
            .query(
                """
                select m.id,p.id,u.nickname,p.nickname from married m join user u on u.id=?
                join user p on p.id=if(m.first_id=u.id,m.second_id,m.first_id)
                where u.id in (m.first_id,m.second_id) for update
                """,
                (r, i) -> new Pair(r.getLong(1), r.getLong(2), r.getString(3), r.getString(4)),
                me)
            .stream()
            .findFirst()
            .orElseThrow(LetterService::missing);
    var existing =
        db.query(
            "select id,body from event_letter where occurrence_id=? and couple_id=? and"
                + " sender_id=?",
            (r, i) -> {
              if (!text.equals(r.getString(2)))
                throw new ResponseStatusException(HttpStatus.CONFLICT);
              return r.getLong(1);
            },
            occurrence,
            pair.id,
            me);
    if (!existing.isEmpty()) return existing.getFirst();
    long now = clock.millis();
    int inserted =
        db.update(
            """
insert into event_letter(occurrence_id,couple_id,sender_id,recipient_id,sender_name,recipient_name,body,sent_at)
select o.id,?,?,?,?,?,?,? from event_occurrence o join event_campaign c on c.id=o.campaign_id
join married m on m.id=? where o.id=? and o.scope_id in (0,m.id)
and submission_starts_at<=? and ?<submission_ends_at and
"""
                + ELIGIBLE,
            pair.id,
            me,
            pair.peer,
            pair.mine,
            pair.theirs,
            text,
            now,
            pair.id,
            occurrence,
            now,
            now);
    if (inserted != 1) throw new ResponseStatusException(HttpStatus.CONFLICT);
    long id = db.queryForObject("select last_insert_id()", Long.class);
    notifications.send(
        List.of(pair.peer), EventType.LETTER_ARRIVED, null, null, "/myvvue/letters/" + id);
    return id;
  }
}
