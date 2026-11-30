package com.exciting.vvue.notification.repository;

import com.exciting.vvue.notification.model.VvueNotification;
import com.exciting.vvue.notification.repository.jpa.VvueNotificationJpaRepository;
import com.exciting.vvue.notification.service.VvueNotificationRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class VvueNotificationRepositoryImpl implements VvueNotificationRepository {

  private final VvueNotificationJpaRepository vvueNotificationJpaRepository;

  @Override
  public boolean acceptsActivity(Long userId, int bit, String groupKey) {
    int mask = vvueNotificationJpaRepository.preferences(userId)
        .map(com.exciting.vvue.notification.settings.NotificationPreferences::getActivityMask).orElse(7);
    return (mask & bit) != 0 && (groupKey == null || vvueNotificationJpaRepository.recentGroup(
        userId, groupKey, java.time.LocalDateTime.now().minusMinutes(1)).isEmpty());
  }

  @Override
  public boolean reminds(Long userId, int days) {
    return vvueNotificationJpaRepository.preferences(userId)
        .orElseGet(com.exciting.vvue.notification.settings.NotificationPreferences::new).reminds(days);
  }

  @Override
  public List<VvueNotification> findByReceiverId(Long userId) {
    return vvueNotificationJpaRepository.findByReceiverId(userId);
  }

  @Override
  public int countUnReadByReceiverId(Long userId) {
    return vvueNotificationJpaRepository.countUnReadByReceiverId(userId);
  }

  @Override
  public void readAllUnReadNotify(Long userId) {
    vvueNotificationJpaRepository.readAllUnReadNotify(userId);
  }

  @Override
  public void readUnReadNotify(Long userId, Long notificationId) {
    vvueNotificationJpaRepository.readUnReadNotify(userId, notificationId);
  }

  @Override
  @org.springframework.transaction.annotation.Transactional
  public void save(VvueNotification vvueNotification) {
    var saved = vvueNotificationJpaRepository.save(vvueNotification);
    if (vvueNotificationJpaRepository.preferences(saved.getReceiverId())
        .map(com.exciting.vvue.notification.settings.NotificationPreferences::quietNow).orElse(false)) return;
    vvueNotificationJpaRepository.queuePush(saved.getId(), saved.getReceiverId());
  }
}
