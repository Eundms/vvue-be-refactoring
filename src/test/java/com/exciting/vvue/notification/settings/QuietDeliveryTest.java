package com.exciting.vvue.notification.settings;

import com.exciting.vvue.notification.model.VvueNotification;
import com.exciting.vvue.notification.repository.VvueNotificationRepositoryImpl;
import com.exciting.vvue.notification.repository.jpa.VvueNotificationJpaRepository;
import java.util.Optional;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.mockito.Mockito.*;

class QuietDeliveryTest {
  @ParameterizedTest
  @ValueSource(booleans={true,false})
  void keepsInboxAndOnlyQueuesPushOutsideQuietHours(boolean quiet) {
    var database = mock(VvueNotificationJpaRepository.class);
    var preferences = mock(NotificationPreferences.class);
    var notice = VvueNotification.builder().id(42L).receiverId(1L).build();
    when(database.save(notice)).thenReturn(notice);
    when(database.preferences(1L)).thenReturn(Optional.of(preferences));
    when(preferences.quietNow()).thenReturn(quiet);
    new VvueNotificationRepositoryImpl(database).save(notice);
    verify(database).save(notice);
    verify(database,times(quiet ? 0 : 1)).queuePush(42L,1L);
  }
}
