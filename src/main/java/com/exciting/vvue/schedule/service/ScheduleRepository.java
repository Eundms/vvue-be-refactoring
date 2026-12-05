package com.exciting.vvue.schedule.service;

import com.exciting.vvue.schedule.dto.res.ArchivedVisit;
import com.exciting.vvue.schedule.model.DateType;
import com.exciting.vvue.schedule.model.Schedule;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ScheduleRepository {

  Optional<Schedule> findByIdAndMarriedId(Long id, Long marriedId);

  List<Schedule> findUpcomingCandidates(Long marriedId, LocalDate today);

  List<Schedule> findCalendarCandidates(Long marriedId, LocalDate start, LocalDate end);

  List<Schedule> findReminderCandidates(LocalDate date);

  Long getScheduleMemoryIdByIdAndScheduleDate(Long scheduleId, LocalDate scheduleDate);

  Optional<Schedule> findById(Long scheduleId);

  Optional<Schedule> lockById(Long id);

  List<ArchivedVisit> findArchivedVisits(Long marriedId, LocalDate start, LocalDate end);

  Schedule save(Schedule from);

  void delete(Schedule schedule);

  boolean existsById(Long scheduleId);

  void saveAll(List<Schedule> schedules);

  List<Schedule> findByMarriedIdAndDateTypeIn(long marriedId, List<DateType> checkDateTypes);
}
