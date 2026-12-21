package com.exciting.vvue.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.exciting.vvue.notification.model.NotificationType;
import com.exciting.vvue.notification.model.VvueNotification;
import com.exciting.vvue.notification.repository.VvueNotificationRepositoryImpl;
import com.exciting.vvue.notification.repository.jpa.VvueNotificationJpaRepository;
import com.exciting.vvue.notification.service.NotificationServiceImpl;
import com.exciting.vvue.notification.settings.NotificationPreferences;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

class TasteNotificationsTest {
  private final VvueNotificationJpaRepository db = mock(VvueNotificationJpaRepository.class);
  private final TasteNotifications events = new TasteNotifications(
      new NotificationServiceImpl(new VvueNotificationRepositoryImpl(db)), db);

  @ParameterizedTest
  @CsvSource({"true,false,1", "true,true,0", "false,false,0", "false,true,0"})
  void onlyPushIsOptional(boolean enabled, boolean quiet, int expectedPush) {
    var prefs = mock(NotificationPreferences.class);
    when(prefs.quietNow()).thenReturn(quiet);
    when(prefs.isTastePushEnabled()).thenReturn(enabled);
    when(db.preferences(4L)).thenReturn(Optional.of(prefs));
    when(db.save(any())).thenAnswer(invocation -> {
      VvueNotification notice = invocation.getArgument(0);
      notice.setId(123L);
      return notice;
    });
    events.issued(4L, 37L, "저녁엔 뭘 할까?");
    var notice = ArgumentCaptor.forClass(VvueNotification.class);
    verify(db).save(notice.capture());
    assertThat(notice.getValue().getContent().getBody()).isEqualTo("저녁엔 뭘 할까?");
    assertThat(notice.getValue().getTargetPath()).isEqualTo("/taste-note/question/37");
    assertThat(notice.getValue().getNotificationType()).isEqualTo(NotificationType.TASTE);
    assertThat(notice.getValue().getIsRead()).isFalse();
    verify(db, times(expectedPush)).queuePush(123L, 4L);
  }

  @Test
  void revealMessageAndReadReceiptOnlyTargetTheIntendedUserAndRound() {
    assertThat(new NotificationPreferences().isTastePushEnabled()).isTrue();
    when(db.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    events.revealed(4L, 37L, "구름");
    var notice = ArgumentCaptor.forClass(VvueNotification.class);
    verify(db).save(notice.capture());
    assertThat(notice.getValue().getReceiverId()).isEqualTo(4L);
    assertThat(notice.getValue().getContent().getBody()).isEqualTo("구름도 답했어요. 같이 볼까요?");
    assertThat(notice.getValue().getTargetPath()).isEqualTo("/taste-note/question/37");
    events.read(4L, 37L);
    verify(db).readTarget(4L, "/taste-note/question/37");
  }
}
