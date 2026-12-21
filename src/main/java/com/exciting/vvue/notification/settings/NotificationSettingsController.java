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

  @PutMapping("/activity/{category}")
  public ResponseEntity<Void> activity(@PathVariable String category, @RequestBody Boolean enabled) {
    int bit = switch(category) { case "schedule" -> 1; case "places" -> 2; case "memory" -> 4; default -> 0; };
    if (bit == 0 || enabled == null) return ResponseEntity.badRequest().build();
    db.update("""
        insert into notification_preferences(user_id,reminder_mask,activity_mask) values(?,130,?)
        on duplicate key update activity_mask=(coalesce(activity_mask,7) & ?) | ?
        """, AuthContext.getUserId(), enabled ? 7 : 7-bit, 7-bit, enabled ? bit : 0);
    return ResponseEntity.noContent().build();
  }

  @PutMapping("/taste")
  public ResponseEntity<Void> taste(@RequestBody Boolean enabled) {
    if (enabled == null) return ResponseEntity.badRequest().build();
    db.update("""
        insert into notification_preferences(user_id,reminder_mask,taste_push) values(?,130,?)
        on duplicate key update taste_push=values(taste_push)
        """, AuthContext.getUserId(), enabled);
    return ResponseEntity.noContent().build();
  }

  @PutMapping("/letter")
  public ResponseEntity<Void> letter(@RequestBody boolean enabled) {
    db.update("""
        insert into notification_preferences(user_id,reminder_mask,letter_push) values(?,130,?)
        on duplicate key update letter_push=values(letter_push)
        """, AuthContext.getUserId(), enabled);
    return ResponseEntity.noContent().build();
  }

  public record QuietHours(String start, String end) {}

  @PutMapping("/quiet")
  public ResponseEntity<Void> quiet(@RequestBody QuietHours hours) {
    String start = hours.start(), end = hours.end();
    String time = "(?:[01][0-9]|2[0-3]):[0-5][0-9]";
    if ((start == null) != (end == null) || (start != null &&
        (!start.matches(time) || !end.matches(time) || start.equals(end)))) return ResponseEntity.badRequest().build();
    db.update("""
        insert into notification_preferences(user_id,reminder_mask,quiet_start,quiet_end) values(?,130,?,?)
        on duplicate key update quiet_start=values(quiet_start),quiet_end=values(quiet_end)
        """, AuthContext.getUserId(), start, end);
    return ResponseEntity.noContent().build();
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
