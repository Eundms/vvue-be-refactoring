package com.exciting.vvue.notification.settings;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.util.List;
import lombok.Getter;

@Entity
@Getter
public class NotificationPreferences {
  @Id private Long userId;
  private int reminderMask = (1 << 1) | (1 << 7);

  private Integer activityMask;
  public int getActivityMask() { return activityMask == null ? 7 : activityMask; }

  private Boolean tastePush;
  public boolean isTastePushEnabled() { return !Boolean.FALSE.equals(tastePush); }

  private Boolean letterPush;
  public boolean isLetterPushEnabled() { return !Boolean.FALSE.equals(letterPush); }

  private String quietStart;
  private String quietEnd;

  public static boolean quietAt(String start, String end, java.time.LocalTime time) {
    if (start == null || end == null) return false;
    var from = java.time.LocalTime.parse(start);
    var until = java.time.LocalTime.parse(end);
    return from.isBefore(until) ? !time.isBefore(from) && time.isBefore(until)
        : !time.isBefore(from) || time.isBefore(until);
  }

  public boolean quietNow() {
    return quietAt(quietStart, quietEnd, java.time.LocalTime.now(java.time.ZoneId.of("Asia/Seoul")));
  }

  public List<Integer> getReminderDays() {
    return List.of(0, 1, 7).stream().filter(this::reminds).toList();
  }

  public boolean reminds(int days) {
    return (reminderMask & (1 << days)) != 0;
  }
}
