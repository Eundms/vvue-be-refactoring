package com.exciting.vvue.schedule;

import com.exciting.vvue.schedule.dto.res.ArchivedVisit;
import com.exciting.vvue.married.model.Married;
import com.exciting.vvue.schedule.dto.req.ScheduleReqDto;
import com.exciting.vvue.schedule.dto.res.ScheduleDailyResDto;
import com.exciting.vvue.schedule.dto.res.ScheduleListResDto;
import com.exciting.vvue.schedule.dto.res.ScheduleResDto;
import com.exciting.vvue.schedule.model.Schedule;
import java.time.LocalDate;
import com.exciting.vvue.schedule.dto.res.CalendarResDto;
import java.util.List;

public interface ScheduleService {

  Schedule addSchedule(Married married, ScheduleReqDto scheduleReqDto, Long userId);

  default Schedule addSchedule(Married married, ScheduleReqDto request) {
    return addSchedule(married, request, null);
  }

  default LocalDate deleteSchedule(Long marriedId, Long scheduleId) {
    return deleteSchedule(marriedId, scheduleId, null);
  }

  CalendarResDto calendar(Long marriedId, int year, int month);

  void addAnniversaryAndBirthday(long marriedId);

  Schedule modifySchedule(Long marriedId, Long scheduleId, ScheduleReqDto scheduleReqDto, Long userId);

  LocalDate deleteSchedule(Long marriedId, Long scheduleId, Long userId);

  ScheduleListResDto getAllSchedule(Married married, long idCursor, int size);

  boolean hasNext(List<ScheduleResDto> scheduleResDtoList, int size);

  List<String> getScheduledDateOnCalendar(Long marriedId, int year, int month);

  ScheduleResDto getSchedule(Long scheduleId, Long marriedId);

  List<ArchivedVisit> getArchivedVisits(Long marriedId, LocalDate date);

  List<ScheduleDailyResDto> getScheduleOnDate(Long marriedId, Long userId, LocalDate date);

  List<Schedule> getReminderSchedules(LocalDate date);

  boolean existsById(Long scheduleId);
}
