package com.exciting.vvue.notification;

import com.exciting.vvue.common.stream.StreamCapacity;
import com.exciting.vvue.notification.repository.jpa.VvueNotificationJpaRepository;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;

class NotificationStreamsTest {
  @Test void closedEmitterReleasesCapacityAndDoesNotBlockOtherConnections() throws Exception {
    var inbox = mock(VvueNotificationJpaRepository.class);
    var streams = new NotificationStreams(inbox, new StreamCapacity());
    for (int i = 0; i < 8; i++) streams.open(1L).complete();
    streams.open(2L);
    streams.refresh();
    streams.open(1L);
    streams.refresh();
    verify(inbox, times(3)).latestId(2L);
  }
}
