package com.exciting.vvue.notification.push;

import com.exciting.vvue.auth.AuthContext;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import nl.martijndwars.webpush.Utils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/notify/push")
@RequiredArgsConstructor
public class WebPushController {
  private final JdbcTemplate db;
  private final WebPushSender sender;

  @Value("${vvue.push.chromium-staging:false}")
  private boolean chromiumStaging;

  record Keys(String p256dh, String auth) {}

  record Subscription(String endpoint, Keys keys) {}

  @GetMapping("/key")
  public Map<String, String> key() {
    return Map.of("publicKey", sender.publicKey());
  }

  @PostMapping
  public ResponseEntity<Void> subscribe(@RequestBody Subscription subscription)
      throws NoSuchAlgorithmException {
    Long user = AuthContext.getUserId();
    if (user == null) return ResponseEntity.status(401).build();
    if (sender.publicKey().isBlank()) return ResponseEntity.status(503).build();
    try {
      if (!validEndpoint(subscription.endpoint()) || subscription.keys() == null)
        return ResponseEntity.badRequest().build();
      byte[] point = Base64.getUrlDecoder().decode(subscription.keys().p256dh());
      if (point.length != 65
          || point[0] != 4
          || Base64.getUrlDecoder().decode(subscription.keys().auth()).length != 16)
        return ResponseEntity.badRequest().build();
      Utils.loadPublicKey(subscription.keys().p256dh());
    } catch (Exception invalid) {
      return ResponseEntity.badRequest().build();
    }
    var id = hash(subscription.endpoint());
    db.update(
        """
        insert into push_device(id,user_id,endpoint,public_key,auth) values(?,?,?,?,?)
        on duplicate key update id=id
        """,
        id,
        user,
        subscription.endpoint(),
        subscription.keys().p256dh(),
        subscription.keys().auth());
    boolean owned =
        db.queryForObject(
                "select count(*) from push_device where id=? and user_id=? and public_key=? and"
                    + " auth=?",
                Integer.class,
                id,
                user,
                subscription.keys().p256dh(),
                subscription.keys().auth())
            == 1;
    return owned ? ResponseEntity.noContent().build() : ResponseEntity.status(409).build();
  }

  private boolean validEndpoint(String endpoint) {
    if (endpoint == null || endpoint.length() > 2048) return false;
    URI uri = URI.create(endpoint);
    String host = uri.getHost();
    return "https".equals(uri.getScheme())
        && uri.getRawUserInfo() == null
        && uri.getFragment() == null
        && (uri.getPort() == -1 || uri.getPort() == 443)
        && host != null
        && (Set.of("fcm.googleapis.com", "web.push.apple.com", "updates.push.services.mozilla.com")
                .contains(host)
            || (chromiumStaging
                && host.equals("jmt17.google.com")
                && uri.getRawQuery() == null
                && uri.getRawPath().matches("/fcm/send/[A-Za-z0-9_:-]+"))
            || host.endsWith(".notify.windows.com")
            || host.endsWith(".push.apple.com"));
  }

  @DeleteMapping
  public ResponseEntity<Void> unsubscribe(@RequestBody Map<String, String> request)
      throws NoSuchAlgorithmException {
    Long user = AuthContext.getUserId();
    if (user == null) return ResponseEntity.status(401).build();
    if (request.get("endpoint") == null) return ResponseEntity.badRequest().build();
    db.update(
        "delete from push_device where id=? and user_id=?", hash(request.get("endpoint")), user);
    return ResponseEntity.noContent().build();
  }

  private static String hash(String endpoint) throws NoSuchAlgorithmException {
    return HexFormat.of()
        .formatHex(
            MessageDigest.getInstance("SHA-256").digest(endpoint.getBytes(StandardCharsets.UTF_8)));
  }
}
