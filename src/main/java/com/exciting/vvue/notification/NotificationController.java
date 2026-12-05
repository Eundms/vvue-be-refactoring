package com.exciting.vvue.notification;

import com.exciting.vvue.auth.AuthContext;
import java.io.IOException;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import com.exciting.vvue.notification.dto.NotReadNotificationDto;
import com.exciting.vvue.notification.dto.VvueNotificationListDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RequestMapping("/notify")
@RestController
@RequiredArgsConstructor
public class NotificationController implements NotificationApi {

  private final NotificationService notificationService;

  @GetMapping
  @Override
  public VvueNotificationListDto getAllNotification(Long nextCursor, @org.springframework.web.bind.annotation.RequestParam(defaultValue = "20") int size) {
    Long userId = AuthContext.getUserId();
    return notificationService.getAllNotificationBy(userId, nextCursor, com.exciting.vvue.common.paging.PageSize.checked(size));
  }

  @GetMapping("/not-read")
  @Override
  public NotReadNotificationDto notReadAlarmExist() {
    Long userId = AuthContext.getUserId();
    return notificationService.getUnReadNotificationBy(userId);
  }

  private final NotificationStreams streams;

  @GetMapping(value = "/stream", produces = "text/event-stream")
  public SseEmitter stream(HttpServletResponse response) throws IOException {
    Long userId = AuthContext.getUserId();
    if (userId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    response.setHeader("Cache-Control", "no-store");
    response.setHeader("X-Accel-Buffering", "no");
    return streams.open(userId);
  }

  @GetMapping("/all-read")
  @Override
  public void allReadUnReadNotify() {
    Long userId = AuthContext.getUserId();
    notificationService.readAllUnReadNotify(userId);
  }

  @GetMapping("/read/{notificationId}")
  @Override
  public void readUnReadNotify(@PathVariable Long notificationId) {
    Long userId = AuthContext.getUserId();
    notificationService.readUnReadNotify(userId, notificationId);
  }
}
