package com.exciting.vvue.notification.push;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.*;
import java.security.Security;
import java.time.Duration;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import nl.martijndwars.webpush.*;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@Slf4j
public class WebPushSender {
  private final String publicKey;
  private final Vapid push;
  private final JdbcTemplate db;
  private final TransactionTemplate transactions;
  private final ObjectMapper json;
  private final HttpClient http =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

  public WebPushSender(
      @Value("${VVUE_VAPID_PUBLIC:}") String publicKey,
      @Value("${VVUE_VAPID_PRIVATE:}") String privateKey,
      @Value("${VVUE_VAPID_SUBJECT:mailto:admin@vvue.local}") String subject,
      JdbcTemplate db,
      TransactionTemplate transactions,
      ObjectMapper json)
      throws Exception {
    this.db = db;
    this.transactions = transactions;
    this.json = json;
    if (publicKey.isBlank() != privateKey.isBlank())
      throw new IllegalArgumentException("Incomplete VAPID key pair");
    this.publicKey = publicKey;
    Security.addProvider(new BouncyCastleProvider());
    this.push = publicKey.isBlank() ? null : new Vapid(publicKey, privateKey, subject);
  }

  private static final class Vapid extends AbstractPushService<Vapid> {
    Vapid(String pub, String priv, String subject) throws java.security.GeneralSecurityException {
      super(pub, priv, subject);
    }

    nl.martijndwars.webpush.HttpRequest encryptRequest(Notification notification) throws Exception {
      return prepareRequest(notification, Encoding.AES128GCM);
    }
  }

  String publicKey() {
    return publicKey;
  }

  @Scheduled(fixedDelay = 3000)
  public void dispatch() {
    if (push == null) return;
    for (int i = 0; i < 10; i++) {
      if (!Boolean.TRUE.equals(transactions.execute(status -> deliverOne()))) break;
    }
  }

  private boolean deliverOne() {
    var jobs =
        db.queryForList(
            """
select q.id,q.attempts,d.id device_id,d.endpoint,d.public_key,d.auth,
       n.id notification_id,n.notification_type,n.title,n.body,n.target_path,
       ((n.notification_type='LETTER' and coalesce(p.letter_push,true)=false)
        or (n.notification_type in ('TASTE','TASTE_REVEALED') and coalesce(p.taste_push,true)=false)) as suppressed,
       p.quiet_start,p.quiet_end
from push_delivery q join push_device d on d.id=q.device_id
join vvue_notification n on n.id=q.notification_id and n.receiver_id=d.user_id
left join notification_preferences p on p.user_id=d.user_id
where q.available_at<=utc_timestamp(6) order by q.available_at,q.id limit 1 for update skip locked
""");
    if (jobs.isEmpty()) return false;
    var job = jobs.get(0);
    if (((Number) job.get("suppressed")).intValue() != 0 || com.exciting.vvue.notification.settings.NotificationPreferences.quietAt(
        (String) job.get("quiet_start"), (String) job.get("quiet_end"),
        java.time.LocalTime.now(java.time.ZoneId.of("Asia/Seoul")))) {
      db.update("delete from push_delivery where id=?", job.get("id"));
      return true;
    }
    int result = 0;
    try {
      var payload =
          json.writeValueAsBytes(
              Map.of(
                  "type",
                  job.get("notification_type"),
                  "title",
                  job.get("title"),
                  "body",
                  job.get("body"),
                  "path",
                  job.get("target_path") == null ? "/notification" : job.get("target_path"),
                  "id",
                  job.get("notification_id")));
      String endpoint = (String) job.get("endpoint");
      var encrypted =
          push.encryptRequest(
              new Notification(
                  endpoint,
                  (String) job.get("public_key"),
                  (String) job.get("auth"),
                  payload,
                  86400));
      var request =
          java.net.http.HttpRequest.newBuilder(URI.create(encrypted.getUrl()))
              .timeout(Duration.ofSeconds(5))
              .POST(java.net.http.HttpRequest.BodyPublishers.ofByteArray(encrypted.getBody()));
      encrypted.getHeaders().forEach(request::header);
      result = http.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      return false;
    } catch (Exception failure) {
      log.warn(
          "Web Push delivery {} failed ({})", job.get("id"), failure.getClass().getSimpleName());
    }
    int attempts = ((Number) job.get("attempts")).intValue();
    if (result == 404 || result == 410) {
      db.update("delete from push_device where id=?", job.get("device_id"));
    } else if ((result == 0 || result == 429 || result >= 500) && attempts < 5) {
      db.update(
          "update push_delivery set attempts=attempts+1,"
              + " available_at=timestampadd(second,?,utc_timestamp(6)) where id=?",
          30 << attempts,
          job.get("id"));
    } else {
      if (result < 200 || result >= 300)
        log.warn("Web Push delivery {} ended with status {}", job.get("id"), result);
      db.update("delete from push_delivery where id=?", job.get("id"));
    }
    return true;
  }
}
