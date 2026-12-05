package com.exciting.vvue.schedule.repository;

import com.exciting.vvue.schedule.dto.res.ArchivedVisit;
import com.exciting.vvue.schedule.model.DateType;
import com.exciting.vvue.schedule.model.Schedule;
import com.exciting.vvue.schedule.repository.jpa.ScheduleJpaRepository;
import com.exciting.vvue.schedule.service.ScheduleRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ScheduleRepositoryImpl implements ScheduleRepository {

  private final ScheduleJpaRepository scheduleJpaRepository;

  @Override
  public Optional<Schedule> findByIdAndMarriedId(Long id, Long marriedId) {
    return scheduleJpaRepository.findByIdAndMarriedId(id, marriedId);
  }

  @Override
  public List<Schedule> findUpcomingCandidates(Long marriedId, LocalDate today) {
    return scheduleJpaRepository.findUpcomingCandidates(marriedId, today);
  }

  @Override
  public List<Schedule> findCalendarCandidates(Long marriedId, LocalDate start, LocalDate end) {
    return scheduleJpaRepository.findCalendarCandidates(marriedId, start, end);
  }

  @Override
  public List<Schedule> findReminderCandidates(LocalDate date) {
    return scheduleJpaRepository.findReminderCandidates(date);
  }

  @Override
  public Long getScheduleMemoryIdByIdAndScheduleDate(Long scheduleId, LocalDate scheduleDate) {
    return scheduleJpaRepository.getScheduleMemoryIdByIdAndScheduleDate(scheduleId, scheduleDate);
  }

  @Override
  public Optional<Schedule> findById(Long scheduleId) {
    return scheduleJpaRepository.findById(scheduleId);
  }

  @Override
  public Optional<Schedule> lockById(Long id) {
    return scheduleJpaRepository.lockById(id);
  }

  @Override
  public List<ArchivedVisit> findArchivedVisits(Long marriedId, LocalDate start, LocalDate end) {
    return scheduleJpaRepository.findArchivedVisits(marriedId, start, end);
  }

  @Override
  public Schedule save(Schedule from) {
    return scheduleJpaRepository.save(from);
  }

  @Override
  public void delete(Schedule schedule) {
    scheduleJpaRepository.delete(schedule);
  }

  @Override
  public boolean existsById(Long scheduleId) {
    return scheduleJpaRepository.existsById(scheduleId);
  }

  @Override
  public void saveAll(List<Schedule> schedules) {
    scheduleJpaRepository.saveAll(schedules);
  }

  @Override
  public List<Schedule> findByMarriedIdAndDateTypeIn(long marriedId,
      List<DateType> checkDateTypes) {
    return scheduleJpaRepository.findByMarriedIdAndDateTypeIn(marriedId, checkDateTypes);
  }
}
