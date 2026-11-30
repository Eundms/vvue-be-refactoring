package com.exciting.vvue.notification.service;

import com.exciting.vvue.notification.NotificationService;
import com.exciting.vvue.notification.dto.NotReadNotificationDto;
import com.exciting.vvue.notification.dto.VvueNotificationListDto;
import com.exciting.vvue.notification.dto.VvueNotificationResDto;
import com.exciting.vvue.notification.model.EventType;
import com.exciting.vvue.notification.model.NotificationContent;
import com.exciting.vvue.notification.model.VvueNotification;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

  private final VvueNotificationRepository vvueNotificationRepository;

  @Override
  @Transactional
  public void send(List<Long> receiverIds, EventType eventType, String[] titleArgs,
      String[] bodyArgs, String targetPath) {
    deliver(receiverIds, eventType, titleArgs, bodyArgs, targetPath, null);
  }

  @Override
  @Transactional
  public void sendPlaceChange(Long recipient, Long scheduleId, String name, String date, String path) {
    deliver(List.of(recipient), EventType.VISIT_CHANGED, null, new String[]{name}, path, scheduleId + ":" + date);
  }

  private void deliver(List<Long> receiverIds, EventType eventType, String[] titleArgs,
      String[] bodyArgs, String targetPath, String groupKey) {
    int activity = switch(eventType) {
      case MEMORY_CREATED -> 4;
      case VISIT_CHANGED -> 2;
      case SCHEDULE_CREATE, SCHEDULE_UPDATED, SCHEDULE_DELETED -> 1;
      default -> 0;
    };
    for (Long receiverId : receiverIds.stream().distinct().toList()) {
      if (eventType.getDetail().equals("REMIND")
          && !vvueNotificationRepository.reminds(receiverId, Integer.parseInt(bodyArgs[bodyArgs.length - 1]))) continue;
      if (activity != 0 && !vvueNotificationRepository.acceptsActivity(receiverId,activity,groupKey)) continue;
      var notification = VvueNotification.builder()
          .receiverId(receiverId)
          .targetPath(targetPath)
          .notificationType(eventType.getType())
          .isRead(false)
          .content(NotificationContent.builder()
              .title(eventType.getTitle(titleArgs))
              .body(eventType.getBody(bodyArgs))
              .build())
          .build();
      notification.setActivityGroup(groupKey);
      vvueNotificationRepository.save(notification);
    }
  }

  @Override
  public VvueNotificationListDto getAllNotificationBy(Long userId, Long nextCursor,
      int size) {
    log.debug("[SIZE]>> " + vvueNotificationRepository.findByReceiverId(userId).size());
    List<VvueNotification> allNotifications =
        vvueNotificationRepository.findByReceiverId(userId);
    List<VvueNotificationResDto> res = allNotifications
        .stream()
        .filter(x -> nextCursor == null || nextCursor < 0 || x.getId() < nextCursor)
        .sorted(Comparator.comparing(VvueNotification::getId).reversed())
        .limit(size)
        .map(VvueNotificationResDto::from)
        .toList();
    log.debug("[SIZE2]>> " + res.size());
    Optional<VvueNotificationResDto> maxValue = res.stream()
        .min(Comparator.comparing(VvueNotificationResDto::getId));
    Long lastCursorId = maxValue.isEmpty() ? -1 : maxValue.get().getId();
    long nextNotifyCnt = allNotifications
        .stream()
        .filter(x -> x.getId() < lastCursorId)
        .count();

    log.debug("[SIZE3] " + res.size());
    return VvueNotificationListDto.builder()
        .vvueNotificationResDtoList(res)
        .lastCursorId(lastCursorId)
        .hasNext(nextNotifyCnt != 0)
        .build();
  }

  @Override
  public NotReadNotificationDto getUnReadNotificationBy(Long userId) {
    int cnt = vvueNotificationRepository.countUnReadByReceiverId(userId);
    return new NotReadNotificationDto(cnt);
  }

  @Transactional
  @Override
  public void readAllUnReadNotify(Long userId) {
    vvueNotificationRepository.readAllUnReadNotify(userId);
  }

  @Transactional
  @Override
  public void readUnReadNotify(Long userId, Long notificationId) {
    vvueNotificationRepository.readUnReadNotify(userId, notificationId);

  }

}
