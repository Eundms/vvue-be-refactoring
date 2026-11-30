package com.exciting.vvue.notification.repository.jpa;

import com.exciting.vvue.notification.model.VvueNotification;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface VvueNotificationJpaRepository extends JpaRepository<VvueNotification, Long> {

  @Query("select p from NotificationPreferences p where p.userId=:userId")
  java.util.Optional<com.exciting.vvue.notification.settings.NotificationPreferences> preferences(Long userId);

  @Query(value="""
      select id from vvue_notification where receiver_id=:userId and activity_group=:groupKey
      and created_at >= :since order by id desc limit 1 for update
      """,nativeQuery=true)
  java.util.Optional<Long> recentGroup(Long userId, String groupKey, java.time.LocalDateTime since);

  @Modifying
  @Query(value = """
      insert into push_delivery(device_id,notification_id,attempts,available_at)
      select id,:notificationId,0,current_timestamp from push_device where user_id=:userId
      """, nativeQuery = true)
  int queuePush(Long notificationId, Long userId);

  @Query("select coalesce(max(n.id), 0) from VvueNotification n where n.receiverId = :userId")
  long latestId(Long userId);

  @Query("select vn from VvueNotification vn where vn.receiverId=:userId")
  List<VvueNotification> findByReceiverId(Long userId);

  @Query("select count(distinct vn.id) from VvueNotification vn where vn.receiverId=:userId and vn.isRead = false")
  int countUnReadByReceiverId(Long userId);

  @Modifying(clearAutomatically = true)
  @Query("update VvueNotification vn set vn.isRead = true where vn.receiverId=:userId and vn.isRead = false")
  void readAllUnReadNotify(Long userId);

  @Modifying(clearAutomatically = true)
  @Query("update VvueNotification vn set vn.isRead = true where vn.id=:notificationId and vn.receiverId=:userId")
  void readUnReadNotify(Long userId, Long notificationId);
}
