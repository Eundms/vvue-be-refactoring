package com.exciting.vvue.picture;

import com.exciting.vvue.auth.AuthContext;
import com.exciting.vvue.married.MarriedService;
import com.exciting.vvue.common.exception.ErrorCode;
import com.exciting.vvue.common.exception.VvueException;
import com.exciting.vvue.picture.repository.PictureRepository;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.services.s3.S3Client;

@RestController
@RequiredArgsConstructor
public class LocalPictureController {
  private final PictureRepository pictures;
  private final MarriedService married;
  private final S3Client storage;
  @Value("${cloud.aws.s3.bucket}")
  private String bucket;

  @GetMapping("/pictures/content/{id}")
  public void read(@PathVariable Long id, HttpServletResponse response) throws IOException {
    Long user = AuthContext.getUserId();
    if (user == null) throw new VvueException(ErrorCode.UNAUTHORIZED_USER);
    var picture = pictures.findById(id).filter(p -> p.isLocalObject())
        .orElseThrow(() -> new VvueException(ErrorCode.PICTURE_NOT_FOUND));
    String key = picture.objectKey();
    boolean allowed = switch (picture.getAccessLevel()) {
      case PUBLIC -> key.startsWith("image/user/");
      case PRIVATE -> key.startsWith("image/user/" + user + "/");
      case MARRIED -> key.startsWith("image/married/" + married.getMarriedIdByUserId(user) + "/");
    };
    if (!allowed) throw new VvueException(ErrorCode.PICTURE_NOT_FOUND);
    try (var image = storage.getObject(r -> r.bucket(bucket).key(key))) {
      String type = image.response().contentType();
      if (type == null || !Set.of("image/jpeg", "image/png", "image/gif", "image/webp", "image/avif").contains(type))
        throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
      response.setContentType(type);
      response.setHeader("Cache-Control", "private, no-store");
      response.setHeader("X-Content-Type-Options", "nosniff");
      image.transferTo(response.getOutputStream());
    }
  }
}
