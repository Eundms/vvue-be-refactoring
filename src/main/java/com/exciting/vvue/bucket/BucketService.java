package com.exciting.vvue.bucket;

import com.exciting.vvue.married.model.Married;
import jakarta.persistence.*;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional
public class BucketService {
  private final EntityManager em;
  private final Clock clock;
  private final ApplicationEventPublisher events;

  public record Changed(long first, long second) {}
  public record Item(long id, long authorId, String title, LocalDate completedOn, long version) {}
  public record Board(long coupleId, LocalDate today, List<Item> items) {}

  private Married couple(long me, boolean write) {
    var query = em.createQuery("""
        select m from Married m where (m.first.id=:me or m.second.id=:me)
        and m.first.id<>m.second.id
        """, Married.class).setParameter("me", me);
    if (write) query.setLockMode(LockModeType.PESSIMISTIC_WRITE);
    return query.getResultList().stream().findFirst()
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
  }

  private Board board(Married pair) {
    var items = em.createQuery("""
        select b from BucketItem b where b.couple=:pair
        order by b.completedOn desc, b.id desc
        """, BucketItem.class).setParameter("pair", pair).getResultList().stream()
        .map(b -> new Item(b.id, b.authorId, b.title, b.completedOn, b.version)).toList();
    return new Board(pair.getId(), LocalDate.now(clock), items);
  }

  @Transactional(readOnly = true)
  public Board list(long me) {
    return board(couple(me, false));
  }

  private static String clean(String title) {
    if (title == null || title.isBlank() || title.strip().length() > 120 || title.lines().count() > 1)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    return title.strip();
  }

  private Board changed(Married pair) {
    em.flush();
    events.publishEvent(new Changed(pair.getFirst().getId(), pair.getSecond().getId()));
    return board(pair);
  }

  public Board add(long me, long coupleId, String title) {
    var pair = couple(me, true);
    if (pair.getId() != coupleId) throw new ResponseStatusException(HttpStatus.CONFLICT);
    em.persist(new BucketItem(pair, me, clean(title)));
    return changed(pair);
  }

  private BucketItem item(Married pair, long id, long version) {
    var b = em.createQuery("select b from BucketItem b where b.id=:id and b.couple=:pair", BucketItem.class)
        .setParameter("pair", pair).setParameter("id", id).getResultList().stream().findFirst()
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    if (b.version != version) throw new ResponseStatusException(HttpStatus.CONFLICT);
    return b;
  }

  public Board rename(long me, long id, long version, String title) {
    var pair = couple(me, true);
    var b = item(pair, id, version);
    if (b.authorId != me) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    b.title = clean(title);
    return changed(pair);
  }

  public Board delete(long me, long id, long version) {
    var pair = couple(me, true);
    var b = item(pair, id, version);
    if (b.authorId != me) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    em.remove(b);
    return changed(pair);
  }

  public Board complete(long me, long id, long version, Boolean done, LocalDate day) {
    var pair = couple(me, true);
    var b = item(pair, id, version);
    var today = LocalDate.now(clock);
    if (done == null || day != null && (!done || day.isAfter(today) || day.getYear() < 1000))
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    b.completedOn = done ? (day == null ? today : day) : null;
    return changed(pair);
  }
}
