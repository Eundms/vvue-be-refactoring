package com.exciting.vvue.memory.repository.jpa;

import com.exciting.vvue.memory.model.ScheduleMemory;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ScheduleMemoryJpaRepository extends JpaRepository<ScheduleMemory, Long> {

  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  List<ScheduleMemory> findByScheduleIdAndMarriedIdOrderById(Long scheduleId, Long marriedId);

  @Query("select sm from ScheduleMemory sm where sm.occurrence.series.id=:scheduleId and sm.married.id=:userMarriedId and sm.occurrence.visitDate=:day")
  ScheduleMemory findByScheduleIdAndMarriedIdAndDate(Long scheduleId, Long userMarriedId,
      LocalDate day);

  @Query("select sm.occurrence.visitDate from ScheduleMemory sm where sm.id=:cursorId and sm.married.id=:marriedId")
  LocalDate findCursorDate(Long marriedId, Long cursorId);

  @Query("""
      select sm from ScheduleMemory sm
      where sm.married.id = :marriedId and (:cursorId <= 0 or
        sm.occurrence.visitDate < :cursorDate or
        (sm.occurrence.visitDate = :cursorDate and sm.id < :cursorId))
      order by sm.occurrence.visitDate desc, sm.id desc
      """)
  List<ScheduleMemory> findByMarriedIdWithCursor(Long marriedId, Long cursorId, LocalDate cursorDate,
      Pageable pageable);

  @Query(value = "select sm from ScheduleMemory sm where sm.married.id=:marriedId")
  List<ScheduleMemory> findAllByMarriedId(Long marriedId);
}
