package com.exciting.vvue.picture.service;

import com.exciting.vvue.common.exception.ErrorCode;
import com.exciting.vvue.common.exception.VvueException;
import com.exciting.vvue.married.MarriedService;
import com.exciting.vvue.picture.model.Picture;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PictureAccess {
  private final MarriedService married;

  public void require(Picture picture, Long viewer, boolean reading) {
    if (viewer == null) throw new VvueException(ErrorCode.UNAUTHORIZED_USER);
    String key = picture.storageKey();
    boolean allowed = key.startsWith("image/user/" + viewer + "/");
    if (!allowed && key.startsWith("image/married/")) {
      Long pair = married.getMarriedIdByUserId(viewer);
      allowed = pair != null && key.startsWith("image/married/" + pair + "/");
    }
    if (!allowed && reading && picture.isProfilePhoto()) {
      Long peer = married.getSpouseId(viewer);
      allowed = peer != null && key.startsWith("image/user/" + peer + "/");
    }
    if (!allowed) throw new VvueException(ErrorCode.PICTURE_NOT_FOUND);
  }
}
