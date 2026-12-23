package com.exciting.vvue.picture;

import com.exciting.vvue.auth.AuthContext;
import com.exciting.vvue.picture.service.PhotoObjectStore;
import com.exciting.vvue.common.exception.ErrorCode;
import com.exciting.vvue.common.exception.VvueException;
import com.exciting.vvue.picture.repository.PictureRepository;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequiredArgsConstructor
public class LocalPictureController {
  private final PictureRepository pictures;
  private final com.exciting.vvue.picture.service.PictureAccess access;
  private final PhotoObjectStore store;

  @GetMapping("/pictures/content/{id}")
  public void read(@PathVariable Long id, HttpServletResponse response) throws IOException {
    Long user = AuthContext.getUserId();
    if (user == null) throw new VvueException(ErrorCode.UNAUTHORIZED_USER);
    var picture = pictures.findById(id).filter(p -> p.isLocalObject() || p.isProfilePhoto())
        .orElseThrow(() -> new VvueException(ErrorCode.PICTURE_NOT_FOUND));
    access.require(picture, user, true);
    store.read(picture.storageKey(), (type, photo) -> {
      if (type == null || !Set.of("image/jpeg", "image/png", "image/gif", "image/webp", "image/avif").contains(type))
        throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
      response.setContentType(type);
      response.setHeader("Cache-Control", "private, no-store");
      response.setHeader("X-Content-Type-Options", "nosniff");
      response.setContentLength(photo.length);
      response.getOutputStream().write(photo);
    });
  }
}
