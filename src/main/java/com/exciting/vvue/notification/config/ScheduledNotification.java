package com.exciting.vvue.notification.config;

import com.exciting.vvue.notification.NotificationService;
import com.exciting.vvue.notification.model.EventType;
import com.exciting.vvue.schedule.ScheduleService;
import com.exciting.vvue.schedule.model.DateType;
import com.exciting.vvue.schedule.model.Schedule;
import com.exciting.vvue.user.model.User;
import com.exciting.vvue.schedule.service.ScheduleTime;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ScheduledNotification {

  private final Clock clock;
  private final ScheduleService scheduleService;
  private final NotificationService notificationService;

  @Scheduled(cron = "0 0 4 * * *", zone = ScheduleTime.ZONE)
  public void reserveDayBeforeSchedule() { //날짜 기반
    // 모든 user에 대해서 스케줄을 확인한다
    LocalDate today = LocalDate.now(clock);
    for (int day : List.of(7, 1, 0)) {
      LocalDate target = today.plusDays(day);
      List<Schedule> schedules = scheduleService.getReminderSchedules(target);
      for (Schedule schedule : schedules) {
        EventType eventType;
        List<Long> receiverIds = new ArrayList<>();
        String[] titleArgs = null;
        String[] bodyArgs = null;

        if (schedule.getDateType() == DateType.WEDDINGANNIVERSARY) {
          // [부부모두] 알림을 등록한다. NotificationType.MARRIED
          User user = schedule.getMarried().getFirst();
          User user2 = schedule.getMarried().getSecond();

          eventType = EventType.WEDDING_REMIND;
          bodyArgs = new String[]{String.valueOf(day)};
          receiverIds.add(user.getId());
          receiverIds.add(user2.getId());

        } else if (schedule.getDateType() == DateType.MALEBIRTHDAY
            || schedule.getDateType() == DateType.FEMALEBIRTHDAY) {

          User user = schedule.getMarried().getFirst();
          if (schedule.getScheduleDate().equals(user.getBirthday())) {
            user = schedule.getMarried().getSecond();
          }

          eventType = EventType.BIRTH_REMIND;
          receiverIds.add(user.getId());
          bodyArgs = new String[]{"" + day};

        } else { // NORMAL
          // [부부모두] 일정
          eventType = EventType.SCHEDULE_REMIND;
          if (schedule.getPersonalOwnerId() != null) {
            receiverIds.add(schedule.getPersonalOwnerId());
          } else {
            receiverIds.add(schedule.getMarried().getFirst().getId());
            receiverIds.add(schedule.getMarried().getSecond().getId());
          }
          bodyArgs = new String[]{schedule.getScheduleName(), String.valueOf(day)};

        }
        notificationService.send(receiverIds, eventType, titleArgs, bodyArgs,
            "/calendar?date=" + target);
      }
    }

  }
}
