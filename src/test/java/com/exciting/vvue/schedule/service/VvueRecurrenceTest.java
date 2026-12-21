package com.exciting.vvue.schedule.service;

import com.exciting.vvue.married.model.Married;
import com.exciting.vvue.schedule.dto.res.ArchivedVisit;
import static com.exciting.vvue.schedule.dto.res.CalendarResDto.Marker.*;
import org.springframework.test.util.ReflectionTestUtils;
import com.exciting.vvue.notification.NotificationService;
import com.exciting.vvue.notification.config.ScheduledNotification;
import com.exciting.vvue.notification.model.EventType;
import com.exciting.vvue.schedule.model.*;
import com.exciting.vvue.user.model.User;
import java.time.*;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class VvueRecurrenceTest {
  @org.junit.jupiter.api.Test
  void repeatEndIncludesTheLastDayAndNeverExtendsOnRetry() {
    LocalDate day = LocalDate.of(2026, 11, 13);
    var schedule = Schedule.builder().scheduleDate(day.minusYears(1)).repeatCycle(RepeatCycle.YEARLY).build();
    schedule.endRepeat(day);
    schedule.endRepeat(day.plusYears(1));
    assertThat(ScheduleOccurrences.occursOn(schedule, day.minusYears(1))).isTrue();
    assertThat(ScheduleOccurrences.occursOn(schedule, day)).isTrue();
    assertThat(ScheduleOccurrences.nextOnOrAfter(schedule, day.plusDays(1))).isEmpty();
  }

  @org.junit.jupiter.api.Test
  void calendarSeparatesSpecialAndSharedMarkersWithoutChangingOwnerSlots() {
    var pair = Married.builder().id(1L).first(User.builder().id(2L).build())
        .second(User.builder().id(3L).build()).build();
    var date = LocalDate.of(2027, 2, 20);
    var shared = Schedule.builder().married(pair).dateType(DateType.NORMAL)
        .scheduleDate(date).repeatCycle(RepeatCycle.NONREPEAT).build();
    var first = Schedule.builder().married(pair).dateType(DateType.NORMAL)
        .scheduleDate(date).repeatCycle(RepeatCycle.NONREPEAT).build();
    var second = Schedule.builder().married(pair).dateType(DateType.NORMAL)
        .scheduleDate(date).repeatCycle(RepeatCycle.NONREPEAT).build();
    ReflectionTestUtils.setField(first, "personalOwnerId", 2L);
    ReflectionTestUtils.setField(second, "personalOwnerId", 3L);
    var repository = mock(ScheduleRepository.class);
    when(repository.findCalendarCandidates(eq(1L), any(), any())).thenReturn(List.of(
        second, shared, first, Schedule.marryAll(pair, date.minusYears(1), DateType.MALEBIRTHDAY),
        Schedule.marryAll(pair, date, DateType.WEDDINGANNIVERSARY)));
    when(repository.findArchivedVisits(eq(1L), any(), any())).thenReturn(
        List.of(new ArchivedVisit(4L, "산책", date.plusDays(1))));
    var result = new ScheduleServiceImpl(Clock.systemUTC(), repository, null, null, null)
        .calendar(1L, 2027, 2);
    assertThat(result.getOwnerSlots().get("2027-02-20")).containsExactly(0, 1, 2);
    assertThat(result.getScheduleMarkers().get("2027-02-20")).containsExactly(SPECIAL, SHARED, FIRST, SECOND);
    assertThat(result.getScheduleMarkers().get("2027-02-21")).containsExactly(SHARED);
  }

  @ParameterizedTest
  @CsvSource({
      "MONTHLY,2027-01-31,2026-12-31,2027-01-31,false",
      "MONTHLY,2027-01-31,2027-01-31,2027-01-31,true",
      "MONTHLY,2027-01-31,2027-02-28,2027-03-31,false",
      "MONTHLY,2027-01-31,2027-03-31,2027-03-31,true",
      "MONTHLY,2027-01-31,2027-04-30,2027-05-31,false",
      "YEARLY,2024-02-29,2020-02-29,2024-02-29,false",
      "YEARLY,2024-02-29,2027-02-28,2028-02-29,false",
      "YEARLY,2024-02-29,2028-02-29,2028-02-29,true",
      "YEARLY,2096-02-29,2100-02-28,2104-02-29,false",
      "NONREPEAT,2027-01-31,2027-01-31,2027-01-31,true"
  })
  void calendarDdayAndRemindersAgree(RepeatCycle cycle, LocalDate start, LocalDate date,
      LocalDate next, boolean occurs) {
    var married = Married.builder().id(1L).first(User.builder().id(2L).build())
        .second(User.builder().id(3L).build()).build();
    var schedule = Schedule.builder().id(4L).married(married).scheduleDate(start)
        .scheduleName("산책").repeatCycle(cycle).dateType(DateType.NORMAL).build();
    var repository = mock(ScheduleRepository.class);
    var schedules = List.of(schedule);
    when(repository.getScheduleMemoryIdByIdAndScheduleDate(4L, date)).thenReturn(null);
    when(repository.findCalendarCandidates(eq(1L), any(), any())).thenReturn(schedules);
    when(repository.findUpcomingCandidates(1L, date)).thenReturn(schedules);
    when(repository.findReminderCandidates(date)).thenReturn(schedules);
    ZoneId zone = ZoneId.of(ScheduleTime.ZONE);
    Clock today = Clock.fixed(date.atStartOfDay(zone).toInstant(), zone);
    var service = new ScheduleServiceImpl(today, repository, null, null, null);
    assertThat(service.getScheduledDateOnCalendar(1L, date.getYear(), date.getMonthValue())
        .contains(date.toString())).isEqualTo(occurs);
    assertThat(service.getScheduleOnDate(1L, 2L, date)).hasSize(occurs ? 1 : 0);
    assertThat(service.getAllSchedule(married, -1, 10).getScheduleResDtoList())
        .singleElement().satisfies(dto -> assertThat(dto.getCurDate()).isEqualTo(next.toString()));

    for (int lead : List.of(1, 7)) {
      Clock reminderDay = Clock.offset(today, Duration.ofDays(-lead));
      var notifications = mock(NotificationService.class);
      new ScheduledNotification(reminderDay, service, notifications).reserveDayBeforeSchedule();
      if (occurs) {
        verify(notifications).send(List.of(2L, 3L), EventType.SCHEDULE_REMIND, null,
            new String[]{"산책", String.valueOf(lead)}, "/calendar?date=" + date);
      }
      verifyNoMoreInteractions(notifications);
    }
  }
}
