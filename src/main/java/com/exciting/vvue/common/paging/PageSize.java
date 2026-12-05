package com.exciting.vvue.common.paging;

import com.exciting.vvue.common.exception.ErrorCode;
import com.exciting.vvue.common.exception.VvueException;

public final class PageSize {
  private PageSize() {}
  public static int checked(int size) {
    if (size < 1 || size > 100)
      throw new VvueException(ErrorCode.BAD_REQUEST, "목록 크기는 1에서 100 사이여야 합니다.");
    return size;
  }
}
