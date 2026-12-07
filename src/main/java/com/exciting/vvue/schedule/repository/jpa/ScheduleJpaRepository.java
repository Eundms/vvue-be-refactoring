package com.exciting.vvue.schedule.repository.jpa;

import com.exciting.vvue.schedule.dto.res.ArchivedVisit;
import com.exciting.vvue.schedule.model.DateType;
import com.exciting.vvue.schedule.model.Schedule;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface ScheduleJpaRepository extends JpaRepository<Schedule, Long> {

  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @Query("select s from Schedule s where s.id=:id and s.married.id=:marriedId")
  Optional<Schedule> lockVisitSchedule(Long id, Long marriedId);

  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @Query("select s from Schedule s where s.id=:id")
  Optional<Schedule> lockById(Long id);

  @Query("select sc from Schedule sc where sc.id=:id and sc.married.id=:marriedId")
  Optional<Schedule> findByIdAndMarriedId(Long id, Long marriedId);

  @Query("select s from Schedule s where s.married.id = :marriedId "
      + "and (s.repeatCycle <> 'NONREPEAT' or s.scheduleDate >= :today)")
  List<Schedule> findUpcomingCandidates(Long marriedId, LocalDate today);

  @Query("select s from Schedule s where s.married.id = :marriedId and s.scheduleDate <= :end "
      + "and (s.repeatCycle <> 'NONREPEAT' or s.scheduleDate >= :start) "
      + "order by case when s.dateType = 'NORMAL' then 1 else 0 end, s.id")
  List<Schedule> findCalendarCandidates(Long marriedId, LocalDate start, LocalDate end);

  @Query("select s from Schedule s join fetch s.married m left join fetch m.first left join fetch m.second "
      + "where s.scheduleDate <= :date and (s.repeatCycle <> 'NONREPEAT' or s.scheduleDate = :date)")
  List<Schedule> findReminderCandidates(LocalDate date);

  @Query("""
      select new com.exciting.vvue.schedule.dto.res.ArchivedVisit(m.id, m.scheduleName, m.occurrence.visitDate)
      from ScheduleMemory m where m.married.id = :marriedId and m.occurrence.visitDate between :start and :end
      and (m.occurrence.series is null or m.occurrence.status = 'CANCELLED')
      order by m.occurrence.visitDate, m.id
      """)
  List<ArchivedVisit> findArchivedVisits(Long marriedId, LocalDate start, LocalDate end);

  @Query("select sm.id from ScheduleMemory sm "
      + "where sm.occurrence.series.id = :id and sm.occurrence.visitDate = :scheduleDate")
  Long getScheduleMemoryIdByIdAndScheduleDate(Long id, LocalDate scheduleDate);

  List<Schedule> findByMarriedIdAndDateTypeIn(long marriedId, List<DateType> checkDateTypes);
}
