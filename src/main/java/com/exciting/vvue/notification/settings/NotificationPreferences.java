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

  public List<Integer> getReminderDays() {
    return List.of(0, 1, 7).stream().filter(this::reminds).toList();
  }

  public boolean reminds(int days) {
    return (reminderMask & (1 << days)) != 0;
  }
}
