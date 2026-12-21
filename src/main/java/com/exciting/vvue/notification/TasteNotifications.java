package com.exciting.vvue.notification;

import com.exciting.vvue.notification.model.EventType;
import com.exciting.vvue.notification.repository.jpa.VvueNotificationJpaRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Only prompts and display names enter the shared inbox and push queue, never answers. */
@Service
@RequiredArgsConstructor
@Transactional
public class TasteNotifications {
  private final NotificationService notifications;
  private final VvueNotificationJpaRepository inbox;

  private static String path(Long roundId) {
    return "/taste-note/question/" + roundId;
  }

  public void issued(Long userId, Long roundId, String prompt) {
    notifications.send(List.of(userId), EventType.TASTE_ISSUED, null, new String[]{prompt}, path(roundId));
  }

  public void revealed(Long firstUserId, Long roundId, String secondNickname) {
    // Leave room for the message in the 255-character inbox column without splitting emoji.
    String name = secondNickname == null || secondNickname.isBlank() ? "상대방" : secondNickname;
    if (name.codePointCount(0, name.length()) > 32) {
      name = name.substring(0, name.offsetByCodePoints(0, 31)) + "…";
    }
    notifications.send(List.of(firstUserId), EventType.TASTE_REVEALED, null, new String[]{name}, path(roundId));
  }

  public void read(Long userId, Long roundId) {
    inbox.readTarget(userId, path(roundId));
  }
}
