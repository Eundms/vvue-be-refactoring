package com.exciting.vvue.picture;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.exciting.vvue.auth.AuthContext;
import com.exciting.vvue.common.exception.VvueException;
import com.exciting.vvue.married.MarriedService;
import com.exciting.vvue.picture.model.AccessLevel;
import com.exciting.vvue.picture.model.Picture;
import com.exciting.vvue.picture.repository.PictureRepository;
import com.exciting.vvue.picture.service.PictureAccess;
import com.exciting.vvue.picture.service.PictureServiceImpl;
import java.util.List;
import org.junit.jupiter.api.Test;

class PictureAccessTest {
  private final MarriedService couples = mock(MarriedService.class);
  private final PictureAccess access = new PictureAccess(couples, mock(PictureRepository.class));

  @Test void profileIsAvailableToOwnerAndConfirmedPartnerOnly() {
    when(couples.getSpouseId(2L)).thenReturn(1L);
    var profile = Picture.builder().url("image/user/1/photo").accessLevel(AccessLevel.PUBLIC).build();
    access.require(profile, 1L, true);
    access.require(profile, 2L, true);
    assertThatThrownBy(() -> access.require(profile, 3L, true)).isInstanceOf(VvueException.class);
    assertThatThrownBy(() -> access.require(profile, null, true)).isInstanceOf(VvueException.class);
    assertThatThrownBy(() -> access.require(profile, 2L, false)).isInstanceOf(VvueException.class);
  }

  @Test void sharedPhotoCanOnlyBeReadWithinItsCouple() {
    var shared = Picture.builder().id(10L).url("image/married/12/photo").accessLevel(AccessLevel.MARRIED).build();
    when(couples.getMarriedIdByUserId(2L)).thenReturn(12L);
    when(couples.getMarriedIdByUserId(3L)).thenReturn(1L);
    access.require(shared, 2L, true);
    assertThatThrownBy(() -> access.require(shared, 3L, true))
        .isInstanceOfSatisfying(VvueException.class, error -> assertThat(error.getErrorCode())
            .isEqualTo(com.exciting.vvue.common.exception.ErrorCode.PICTURE_NOT_FOUND));
  }

  @Test void attachmentRequiresBothPurposeAndExactOwner() {
    var purpose = com.exciting.vvue.picture.model.PictureUsedFor.MARRIED_RELATED;
    var shared = Picture.builder().url("image/married/12/photo").accessLevel(AccessLevel.MARRIED).build();
    assertThat(shared.belongsTo(purpose, 12L)).isTrue();
    assertThat(shared.belongsTo(purpose, 1L)).isFalse();
    assertThat(shared.belongsTo(com.exciting.vvue.picture.model.PictureUsedFor.USER_PROFILE, 12L)).isFalse();
  }

  @Test void sharedDeletionChecksEntireBatchBeforeChangingAnything() {
    var pictures = mock(PictureRepository.class);
    var service = new PictureServiceImpl(pictures, access);
    var own = Picture.builder().id(10L).url("image/user/1/photo").build();
    var shared = Picture.builder().id(11L).url("image/married/5/photo").build();
    var other = Picture.builder().id(12L).url("image/married/6/photo").build();
    when(couples.getMarriedIdByUserId(1L)).thenReturn(5L);
    when(couples.getMarriedIdByUserId(2L)).thenReturn(5L);
    access.require(shared, 2L, false);
    AuthContext.setUserId(1L);
    try {
      when(pictures.lockForMemory(any())).thenReturn(List.of(own, other), List.of(own, shared));
      assertThatThrownBy(() -> service.deleteMulti(List.of(10L, 12L))).isInstanceOf(VvueException.class);
      verify(pictures, never()).markUnusedDeleted(anyCollection());
      service.deleteMulti(List.of(10L, 11L));
      verify(pictures).markUnusedDeleted(java.util.Set.of(10L, 11L));
    } finally {
      AuthContext.clear();
    }
  }
}
