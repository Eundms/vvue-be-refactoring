package com.exciting.vvue.notification.settings;

import com.exciting.vvue.auth.AuthContext;
import com.exciting.vvue.notification.repository.jpa.VvueNotificationJpaRepository;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/notify/settings")
@RequiredArgsConstructor
public class NotificationSettingsController {
  private final VvueNotificationJpaRepository inbox;
  private final JdbcTemplate db;

  @GetMapping
  public NotificationPreferences get() {
    return inbox.preferences(AuthContext.getUserId()).orElseGet(NotificationPreferences::new);
  }

  @PutMapping("/reminders")
  public ResponseEntity<Void> reminders(@RequestBody Set<Integer> days) {
    if (days == null || days.stream().anyMatch(d -> d == null || !Set.of(0,1,7).contains(d)))
      return ResponseEntity.badRequest().build();
    int mask = days.stream().mapToInt(d -> 1 << d).sum();
    db.update("""
        insert into notification_preferences(user_id,reminder_mask) values(?,?)
        on duplicate key update reminder_mask=values(reminder_mask)
        """, AuthContext.getUserId(), mask);
    return ResponseEntity.noContent().build();
  }
}
