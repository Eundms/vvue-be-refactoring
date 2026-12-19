package com.exciting.vvue.picture.service;

import com.exciting.vvue.picture.model.PhotoObjectLease;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.services.s3.S3Client;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PhotoObjectCleanup {
  private final EntityManager em;
  private final JdbcTemplate db;
  private final S3Client storage;
  @Value("${cloud.aws.s3.bucket}") private String bucket;

  private static long tomorrow() {
    return Instant.now().plus(Duration.ofDays(1)).getEpochSecond();
  }

  // Commit before the object upload so rollback and process crashes leave a retryable record.
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void reserve(String key, String pictureUrl) {
    em.persist(new PhotoObjectLease(key, pictureUrl, tomorrow()));
  }

  @com.exciting.vvue.common.logging.BackgroundPoll
  public List<String> due() {
    return em.createQuery("select l.objectKey from PhotoObjectLease l where l.checkAfter <= :now order by l.checkAfter", String.class)
        .setParameter("now", Instant.now().getEpochSecond()).setMaxResults(32).getResultList();
  }

  @Transactional
  public void collect(String key) {
    var lease = em.find(PhotoObjectLease.class, key, LockModeType.PESSIMISTIC_WRITE);
    if (lease == null || !lease.due()) return;
    List<Long> ids = db.queryForList("select id from picture where url = ? for update", Long.class, lease.pictureUrl());
    for (long id : ids) {
      boolean referenced = Boolean.TRUE.equals(db.queryForObject("""
          select exists(select 1 from user where picture_id=?)
              or exists(select 1 from married where picture_id=?)
              or exists(select 1 from home_photo_period where picture_id=?)
              or exists(select 1 from usermemory where picture_id=?)
              or exists(select 1 from placememory_image where picture_id=?)
          """, Boolean.class, id, id, id, id, id));
      if (referenced) {
        lease.defer(tomorrow());
        return;
      }
    }
    if (!ids.isEmpty() && db.update("update picture set is_deleted=true where url=? and is_deleted=false", lease.pictureUrl()) > 0) {
      // Commit the tombstone before any irreversible object operation.
      return;
    }
    storage.deleteObject(b -> b.bucket(bucket).key(key));
    em.remove(lease);
  }
}
