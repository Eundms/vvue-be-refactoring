package com.exciting.vvue.common.paging;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import com.exciting.vvue.common.exception.VvueException;
class PageSizeTest {
  @Test void acceptsBoundariesAndRejectsInvalidSizes() {
    assertThat(PageSize.checked(1)).isEqualTo(1);
    assertThat(PageSize.checked(100)).isEqualTo(100);
    for (int size : new int[]{-1, 0, 101})
      assertThatThrownBy(() -> PageSize.checked(size)).isInstanceOf(VvueException.class);
  }
}
