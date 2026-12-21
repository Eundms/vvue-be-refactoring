package com.exciting.vvue.schedule.service;

import com.exciting.vvue.schedule.dto.res.ArchivedVisit;
import com.exciting.vvue.common.exception.ErrorCode;
import com.exciting.vvue.common.exception.VvueException;
import com.exciting.vvue.married.model.Married;
import com.exciting.vvue.married.service.MarriedRepository;
import com.exciting.vvue.memory.MemoryService;
import com.exciting.vvue.memory.service.UserMemoryRepository;
import com.exciting.vvue.schedule.ScheduleService;
import com.exciting.vvue.schedule.dto.req.ScheduleReqDto;
import com.exciting.vvue.schedule.dto.res.ScheduleDailyResDto;
import com.exciting.vvue.schedule.dto.res.ScheduleListResDto;
import com.exciting.vvue.schedule.dto.res.ScheduleResDto;
import com.exciting.vvue.schedule.model.DateType;
import com.exciting.vvue.schedule.model.ScheduleOccurrences;
import com.exciting.vvue.schedule.model.Schedule;
import java.time.Clock;
import java.time.YearMonth;
import java.util.Comparator;
import java.time.LocalDate;
import com.exciting.vvue.schedule.dto.res.CalendarResDto;
import com.exciting.vvue.schedule.dto.res.CalendarResDto.Marker;
import java.util.EnumSet;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class ScheduleServiceImpl implements ScheduleService {

  private final Clock clock;
  private final ScheduleRepository scheduleRepository;
  private final MarriedRepository marriedRepository;
  private final UserMemoryRepository userMemoryRepository;
  private final MemoryService memoryService;

  @Override
  public List<Schedule> getReminderSchedules(LocalDate date) {
    return scheduleRepository.findReminderCandidates(date).stream()
        .filter(schedule -> ScheduleOccurrences.occursOn(schedule, date))
        .toList();
  }

  @Override
  public boolean existsById(Long scheduleId) {
    return scheduleRepository.existsById(scheduleId);
  }

  // 일정 조회
  @Override
  public ScheduleResDto getSchedule(Long scheduleId, Long marriedId) {
    // 없는 일정을 조회하려고 하는 경우 404
    Schedule schedule =
        scheduleRepository
            .findByIdAndMarriedId(scheduleId, marriedId)
            .orElseThrow(() -> new VvueException(ErrorCode.SCHEDULE_NOT_FOUND));
    return ScheduleResDto.forVisit(schedule, schedule.getScheduleDate());
  }

  // 일정 등록
  @Override
  public Schedule addSchedule(Married married, ScheduleReqDto scheduleReqDto, Long userId) {
    Schedule schedule = scheduleRepository.save(Schedule.from(scheduleReqDto, married, userId));
    schedule.initializeVisit(scheduleReqDto);
    return schedule;
  }

  // 결혼기념일과 생일을 등록하는 메서드
  @Override
  @Transactional
  public void addAnniversaryAndBirthday(long marriedId) {
    Married married =
        marriedRepository
            .findByMarriedIdWithDetails(marriedId)
            .orElseThrow(() -> new VvueException(ErrorCode.MARRIED_INFO_NOT_FOUND));

    List<DateType> checkDateTypes = List.of(
        DateType.WEDDINGANNIVERSARY,
        DateType.MALEBIRTHDAY,
        DateType.FEMALEBIRTHDAY
    );

    List<Schedule> existingSchedules = scheduleRepository.findByMarriedIdAndDateTypeIn(marriedId,
        checkDateTypes);

    List<Schedule> schedulesToSave = new ArrayList<>();

    if (married.getMarriedDay() != null) {
      existingSchedules.stream().filter(schedule -> schedule.getDateType() == DateType.WEDDINGANNIVERSARY)
          .forEach(schedule -> schedule.updateAnniversaryDate(married.getMarriedDay()));
    }
    if (married.getMarriedDay() != null && existingSchedules.stream()
        .noneMatch(schedule -> schedule.getDateType() == DateType.WEDDINGANNIVERSARY)) {
      schedulesToSave.add(
          Schedule.marryAll(married, married.getMarriedDay(), DateType.WEDDINGANNIVERSARY));
    }

    if (existingSchedules.stream()
        .noneMatch(schedule -> schedule.getDateType() == DateType.MALEBIRTHDAY)) {
      schedulesToSave.add(
          Schedule.marryAll(married, married.getFirst().getBirthday(), DateType.MALEBIRTHDAY));
    }

    if (existingSchedules.stream()
        .noneMatch(schedule -> schedule.getDateType() == DateType.FEMALEBIRTHDAY)) {
      schedulesToSave.add(
          Schedule.marryAll(married, married.getSecond().getBirthday(), DateType.FEMALEBIRTHDAY));
    }

    // 중복되지 않은 일정만 저장
    if (!schedulesToSave.isEmpty()) {
      scheduleRepository.saveAll(schedulesToSave);
      schedulesToSave.forEach(schedule -> schedule.initializeVisit(null));
    }
  }

  // 일정 등록
  @Override
  public Schedule modifySchedule(Long marriedId, Long scheduleId, ScheduleReqDto scheduleReqDto, Long userId) {
    // 없는 일정을 수정하려고 하는 경우 404
    Schedule schedule =
        scheduleRepository
            .lockById(scheduleId)
            .orElseThrow(() -> new VvueException(ErrorCode.SCHEDULE_NOT_FOUND));
    if (!schedule.getMarried().getId().equals(marriedId)) {
      throw new VvueException(ErrorCode.FORBIDDEN_ACCESS);
    }
    // 받아온 schedule의 일정명, 날짜, 반복 여부를 바꿔준다.
    schedule.checkEditor(userId);
    schedule.updateSchedule(scheduleReqDto);
    return schedule;
  }

  // 일정 삭제
  @Override
  @Transactional
  public LocalDate deleteSchedule(Long marriedId, Long scheduleId, Long userId) {
    // 없는 일정을 삭제하려고 하는 경우 404
    Schedule schedule =
        scheduleRepository
            .lockById(scheduleId)
            .orElseThrow(() -> new VvueException(ErrorCode.SCHEDULE_NOT_FOUND));
    if (!schedule.getMarried().getId().equals(marriedId)) {
      throw new VvueException(ErrorCode.FORBIDDEN_ACCESS);
    }
    schedule.checkEditor(userId);
    if (schedule.getRepeatCycle() != com.exciting.vvue.schedule.model.RepeatCycle.NONREPEAT) {
      var today = LocalDate.now(clock);
      schedule.endRepeat(today);
      return today;
    }
    if (schedule.getOccurrences().values().stream().anyMatch(v ->
        scheduleRepository.getScheduleMemoryIdByIdAndScheduleDate(scheduleId, v.getVisitDate()) != null)) {
      schedule.getOccurrences().values().forEach(com.exciting.vvue.schedule.model.ScheduleOccurrence::cancel);
      return schedule.getScheduleDate();
    }
    memoryService.deleteForSchedule(scheduleId, marriedId);
    schedule.getOccurrences().values().forEach(com.exciting.vvue.schedule.model.ScheduleOccurrence::detachFromSeries);
    schedule.getOccurrences().clear();
    scheduleRepository.delete(schedule);
    return schedule.getScheduleDate();
  }

  // D-day 모든 스케쥴 가져오기
  @Override
  @Transactional(readOnly=true)
  public ScheduleListResDto getAllSchedule(Married married, long idCursor, int size) {

    LocalDate today = LocalDate.now(clock);
    List<ScheduleResDto> upcoming = scheduleRepository.findUpcomingCandidates(married.getId(), today)
        .stream()
        .flatMap(schedule -> ScheduleOccurrences.nextOnOrAfter(schedule, today).stream()
            .map(date -> ScheduleResDto.forVisit(schedule, date)))
        .sorted(Comparator.comparing((ScheduleResDto dto) -> dto.getDateType() == DateType.NORMAL)
            .thenComparing(ScheduleResDto::getCurDate).thenComparing(ScheduleResDto::getId))
        .toList();
    int first = 0;
    if (idCursor > 0) {
      for (int i = 0; i < upcoming.size(); i++) {
        if (upcoming.get(i).getId() == idCursor) {
          first = i + 1;
          break;
        }
      }
    }
    int end = first + Math.min(size, upcoming.size() - first);
    List<ScheduleResDto> scheduleResDtoList = upcoming.subList(first, end);
    boolean hasNext = end < upcoming.size();
    long lastId = scheduleResDtoList.isEmpty() ? -1L : upcoming.get(end - 1).getId();

    return ScheduleListResDto.builder()
        .scheduleResDtoList(scheduleResDtoList)
        .hasNext(hasNext)
        .lastId(lastId)
        .build();
  }

  // 무한 스크롤에서 다음 row가 있는지 확인
  @Override
  public boolean hasNext(List<ScheduleResDto> scheduleResDtoList, int size) {
    if (scheduleResDtoList.size() > size) {
      scheduleResDtoList.remove(size);
      return true;
    }
    return false;
  }

  // year년 month월의 모든 스케쥴을 가져온다.
  @Override
  public List<String> getScheduledDateOnCalendar(Long marriedId, int year, int month) {
    return calendar(marriedId, year, month).getScheduledDates();
  }

  @Override
  public CalendarResDto calendar(Long marriedId, int year, int month) {
    var slots = new TreeMap<String, Set<Integer>>();
    var markers = new TreeMap<String, Set<Marker>>();
    YearMonth period = YearMonth.of(year, month);
    LocalDate start = period.atDay(1);
    LocalDate end = period.atEndOfMonth();
    // A changed rule and an independently planned visit can both occur in one month.
    scheduleRepository.findCalendarCandidates(marriedId, start, end).stream()
        .forEach(schedule -> {
          Long owner = schedule.getPersonalOwnerId();
          int slot = owner == null ? 0 : owner.equals(schedule.getMarried().getFirst().getId()) ? 1 : 2;
          Marker marker = schedule.getDateType() != DateType.NORMAL ? Marker.SPECIAL
              : slot == 0 ? Marker.SHARED : slot == 1 ? Marker.FIRST : Marker.SECOND;
          java.util.stream.Stream.iterate(
            ScheduleOccurrences.nextOnOrAfter(schedule, start),
            next -> next.isPresent() && !next.get().isAfter(end),
            next -> ScheduleOccurrences.nextOnOrAfter(schedule, next.orElseThrow().plusDays(1)))
            .forEach(day -> {
              String date = day.orElseThrow().toString();
              slots.computeIfAbsent(date, key -> new TreeSet<>()).add(slot);
              markers.computeIfAbsent(date, key -> EnumSet.noneOf(Marker.class)).add(marker);
            });
        });
    scheduleRepository.findArchivedVisits(marriedId, start, end).forEach(visit -> {
      String date = visit.date().toString();
      slots.computeIfAbsent(date, key -> new TreeSet<>()).add(0);
      markers.computeIfAbsent(date, key -> EnumSet.noneOf(Marker.class)).add(Marker.SHARED);
    });
    return new CalendarResDto(year, month, List.copyOf(slots.keySet()), slots, markers);
  }

  @Override
  public List<ArchivedVisit> getArchivedVisits(Long marriedId, LocalDate date) {
    return scheduleRepository.findArchivedVisits(marriedId, date, date);
  }

  @Override
  @Transactional(readOnly=true)
  public List<ScheduleDailyResDto> getScheduleOnDate(Long marriedId, Long userId, LocalDate date) {
    return
        scheduleRepository.findCalendarCandidates(marriedId, date, date).stream()
            .filter(schedule -> ScheduleOccurrences.occursOn(schedule, date))
            .sorted(Comparator.comparing(Schedule::getStartTime, Comparator.nullsFirst(Comparator.naturalOrder())))
            .map(schedule -> ScheduleResDto.forVisit(schedule, date))
            .map(
                scheduleResDto -> {
                  LocalDate day = LocalDate.parse(scheduleResDto.getCurDate(),
                      DateTimeFormatter.ofPattern("yyyy-MM-dd"));
                  Long memoryId = scheduleRepository.getScheduleMemoryIdByIdAndScheduleDate(
                      scheduleResDto.getId(),
                      day
                  );
                  boolean wroteMemory = false;
                  if (memoryId != null) {
                    wroteMemory =
                        userMemoryRepository.findByUserIdAndScheduleMemoryId(userId, memoryId, day)
                            != null;
                  }
                  return ScheduleDailyResDto.from(
                      scheduleResDto.setCurDate(date), memoryId, wroteMemory);
                })
            .collect(Collectors.toList());
  }
}
