package com.exciting.vvue.notification;

import com.exciting.vvue.notification.dto.NotReadNotificationDto;
import com.exciting.vvue.notification.dto.VvueNotificationListDto;
import com.exciting.vvue.notification.model.EventType;
import java.util.List;

public interface NotificationService {

  void sendPlaceChange(Long recipient, Long scheduleId, String name, String date, String path);

  void send(List<Long> receiverIds, EventType eventType, String[] titleArgs,
      String[] bodyArgs, String targetPath);

  VvueNotificationListDto getAllNotificationBy(Long userId, Long nextCursor, int size);

  NotReadNotificationDto getUnReadNotificationBy(Long userId);

  void readAllUnReadNotify(Long userId);

  void readUnReadNotify(Long userId, Long notifyId);
}
