package com.exciting.vvue.memory.repository;

import com.exciting.vvue.memory.model.ScheduleMemory;
import com.exciting.vvue.memory.repository.jpa.ScheduleMemoryJpaRepository;
import com.exciting.vvue.memory.service.ScheduleMemoryRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ScheduleMemoryRepositoryImpl implements ScheduleMemoryRepository {

  private final ScheduleMemoryJpaRepository scheduleMemoryJpaRepository;

  @Override
  public ScheduleMemory findByScheduleIdAndMarriedIdAndDate(Long scheduleId, Long userMarriedId,
      LocalDate day) {
    return scheduleMemoryJpaRepository.findByScheduleIdAndMarriedIdAndDate(scheduleId,
        userMarriedId, day);
  }

  @Override
  public List<ScheduleMemory> findByMarriedIdWithCursor(Long marriedId, Long cursorId, LocalDate cursorDate,
      int size) {
    if (cursorDate == null && cursorId != null && cursorId > 0) {
      cursorDate = scheduleMemoryJpaRepository.findCursorDate(marriedId, cursorId);
      if (cursorDate == null) return List.of();
    }
    Pageable pageable = PageRequest.of(0, size);
    return scheduleMemoryJpaRepository.findByMarriedIdWithCursor(marriedId, cursorId == null ? -1L : cursorId, cursorDate,
        pageable);
  }

  @Override
  public List<ScheduleMemory> findAllByMarriedId(Long marriedId) {
    return scheduleMemoryJpaRepository.findAllByMarriedId(marriedId);
  }

  @Override
  public List<ScheduleMemory> findVisitsForSchedule(Long scheduleId, Long marriedId) {
    return scheduleMemoryJpaRepository.findByScheduleIdAndMarriedIdOrderById(scheduleId, marriedId);
  }

  @Override
  public ScheduleMemory save(ScheduleMemory scheduleMemory) {
    return scheduleMemoryJpaRepository.save(scheduleMemory);
  }

  @Override
  public Optional<ScheduleMemory> findById(Long scheduleMemoryId) {
    return scheduleMemoryJpaRepository.findById(scheduleMemoryId);
  }

  @Override
  public void deleteById(Long memoryId) {
    scheduleMemoryJpaRepository.deleteById(memoryId);
  }
}
