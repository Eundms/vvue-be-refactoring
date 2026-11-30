package com.exciting.vvue.notification.service;

import com.exciting.vvue.notification.model.VvueNotification;
import java.util.List;
import org.springframework.stereotype.Repository;

@Repository
public interface VvueNotificationRepository {

  List<VvueNotification> findByReceiverId(Long userId);

  int countUnReadByReceiverId(Long userId);

  void readAllUnReadNotify(Long userId);

  void readUnReadNotify(Long userId, Long notificationId);

  boolean acceptsActivity(Long userId, int bit, String groupKey);
  boolean reminds(Long userId, int days);

  void save(VvueNotification vvueNotification);
}
