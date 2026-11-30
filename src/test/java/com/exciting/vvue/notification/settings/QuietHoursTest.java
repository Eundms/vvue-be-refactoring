package com.exciting.vvue.notification.settings;

import java.time.LocalTime;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.assertj.core.api.Assertions.assertThat;

class QuietHoursTest {
  @ParameterizedTest
  @CsvSource({"23:00,08:00,23:00,true","23:00,08:00,00:00,true","23:00,08:00,08:00,false",
      "09:00,12:00,08:59,false","09:00,12:00,10:00,true"})
  void checksSeoulTime(String start,String end,String now,boolean expected) {
    assertThat(NotificationPreferences.quietAt(start,end,LocalTime.parse(now))).isEqualTo(expected);
  }
}
