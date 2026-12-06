package com.exciting.vvue.memory.service;

import com.exciting.vvue.common.exception.ErrorCode;
import com.exciting.vvue.common.exception.VvueException;
import java.util.List;
import org.springframework.util.StringUtils;

final class MemoryContent {
  private MemoryContent() {}

  static boolean hasPlaceRecord(String comment, Float rating, List<Long> photos) {
    return StringUtils.hasText(comment) || (rating != null && rating > 0) || !photos.isEmpty();
  }

  static void requireRecord(String comment, Long cover, List<?> recordedPlaces) {
    if (!StringUtils.hasText(comment) && cover == null && recordedPlaces.isEmpty()) {
      throw new VvueException(ErrorCode.BAD_REQUEST);
    }
  }
}
