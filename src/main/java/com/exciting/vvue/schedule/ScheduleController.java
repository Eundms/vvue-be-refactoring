package com.exciting.vvue.schedule;

import static com.exciting.vvue.notification.model.EventType.SCHEDULE_CREATE;
import static com.exciting.vvue.notification.model.EventType.SCHEDULE_DELETED;
import static com.exciting.vvue.notification.model.EventType.SCHEDULE_UPDATED;

import com.exciting.vvue.common.annotation.AuthenticatedMarried;
import com.exciting.vvue.common.annotation.AuthenticatedUser;
import com.exciting.vvue.common.annotation.RequireMarried;
import com.exciting.vvue.common.dto.MessageResDto;
import com.exciting.vvue.married.model.Married;
import com.exciting.vvue.notification.NotificationService;
import com.exciting.vvue.schedule.dto.req.CalendarSearchReqDto;
import com.exciting.vvue.schedule.dto.req.SchedulePagingReqDto;
import com.exciting.vvue.schedule.dto.req.ScheduleReqDto;
import com.exciting.vvue.schedule.dto.res.CalendarResDto;
import com.exciting.vvue.schedule.dto.res.ScheduleDailyListResDto;
import com.exciting.vvue.schedule.dto.res.ScheduleDailyResDto;
import com.exciting.vvue.schedule.dto.res.ScheduleIdResDto;
import com.exciting.vvue.schedule.dto.res.ScheduleListResDto;
import com.exciting.vvue.schedule.dto.res.ScheduleResDto;
import com.exciting.vvue.schedule.model.Schedule;
import jakarta.validation.Valid;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/schedules")
@RequiredArgsConstructor
@RequireMarried
public class ScheduleController implements ScheduleApi {

  private final ScheduleService scheduleService;
  private final NotificationService notificationService;

  @GetMapping("/{scheduleId}")
  @Override
  public ScheduleResDto get(
      @PathVariable("scheduleId") Long scheduleId,
      @AuthenticatedMarried Married married) {

    return scheduleService.getSchedule(scheduleId, married.getId());
  }

  @PostMapping
  @Override
  @Transactional
  public ScheduleIdResDto add(
      @jakarta.validation.Valid @RequestBody ScheduleReqDto scheduleReqDto,
      @AuthenticatedUser Long userId,
      @AuthenticatedMarried Married married) {

    Schedule schedule = scheduleService.addSchedule(married, scheduleReqDto, userId);

    if (schedule.getPersonalOwnerId() != null) return ScheduleIdResDto.of(schedule.getId());
    Long peerId = married.getPeerId(userId);
    notificationService.send(
        List.of(peerId),
        SCHEDULE_CREATE,
        new String[]{schedule.getScheduleName()},
        new String[]{schedule.getScheduleName(), schedule.getScheduleDate().toString()},
        "/d-day/" + schedule.getId()
    );

    return ScheduleIdResDto.of(schedule.getId());
  }

  @PostMapping("/marry")
  @Override
  public MessageResDto addMarry(@AuthenticatedMarried Married married) {
    scheduleService.addAnniversaryAndBirthday(married.getId());
    return MessageResDto.of("기념일 생일 등록 성공");
  }

  @PutMapping("/{scheduleId}")
  @Override
  @Transactional
  public ScheduleIdResDto modify(
      @PathVariable("scheduleId") Long scheduleId,
      @jakarta.validation.Valid @RequestBody ScheduleReqDto scheduleReqDto,
      @AuthenticatedUser Long userId,
      @AuthenticatedMarried Married married) {

    var before = get(scheduleId, married);
    Schedule schedule = scheduleService.modifySchedule(married.getId(), scheduleId, scheduleReqDto, userId);

    if (schedule.getPersonalOwnerId() != null) return ScheduleIdResDto.of(schedule.getId());
    Long peerId = married.getPeerId(userId);
    boolean metadataChanged = !before.getScheduleName().equals(schedule.getScheduleName())
        || !java.util.Objects.equals(before.getStartTime(), java.util.Objects.toString(schedule.getStartTime(), null))
        || !java.util.Objects.equals(before.getEndTime(), java.util.Objects.toString(schedule.getEndTime(), null))
        || !before.getScheduleDate().equals(schedule.getScheduleDate().toString())
        || before.getRepeatCycle() != schedule.getRepeatCycle();
    if (!metadataChanged) {
      if (!java.util.Objects.equals(before.getPlannedStops(), schedule.getPlannedStops())
          || !before.getPlannedPlaces().equals(schedule.getPlannedPlaces() == null ? List.of() : schedule.getPlannedPlaces())) {
        notificationService.sendPlaceChange(peerId, scheduleId, schedule.getScheduleName(), "series", "/d-day/" + scheduleId);
      }
      return ScheduleIdResDto.of(scheduleId);
    }
    notificationService.send(
        List.of(peerId),
        SCHEDULE_UPDATED,
        new String[]{schedule.getScheduleName()},
        new String[]{schedule.getScheduleName(), schedule.getScheduleDate().toString()},
        "/d-day/" + schedule.getId()
    );

    return ScheduleIdResDto.of(schedule.getId());
  }

  @DeleteMapping("/{scheduleId}")
  @Override
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public MessageResDto delete(
      @PathVariable("scheduleId") Long scheduleId,
      @AuthenticatedUser Long userId,
      @AuthenticatedMarried Married married) {

    var before = get(scheduleId, married);
    var deletedDate = scheduleService.deleteSchedule(married.getId(), scheduleId, userId);
    if (before.getPersonalOwnerId() != null) return MessageResDto.of("일정 삭제 성공");

    notificationService.send(
        List.of(married.getPeerId(userId)),
        SCHEDULE_DELETED,
        null,
        null,
        "/calendar?date=" + deletedDate
    );

    return MessageResDto.of("일정 삭제 성공");
  }

  @GetMapping("/calendar")
  @Override
  public CalendarResDto getCalendar(
      @Valid @ModelAttribute CalendarSearchReqDto searchReqDto,
      @AuthenticatedMarried Married married) {

    int year = searchReqDto.getYear();
    int month = searchReqDto.getMonth();
    return scheduleService.calendar(married.getId(), year, month);
  }

  @GetMapping("/calendar-daily")
  @Override
  public ScheduleDailyListResDto getDaily(
      @RequestParam("date") LocalDate date,
      @AuthenticatedUser Long userId,
      @AuthenticatedMarried Married married) {

    List<ScheduleDailyResDto> schedules = scheduleService.getScheduleOnDate(married.getId(), userId, date);
    return ScheduleDailyListResDto.of(date, schedules, scheduleService.getArchivedVisits(married.getId(), date));
  }

  @GetMapping("/dday")
  @Override
  public ScheduleListResDto getDday(
      @Valid @ModelAttribute SchedulePagingReqDto pagingReqDto,
      @AuthenticatedMarried Married married) {

    long idCursor = pagingReqDto.getIdCursor() != null ? pagingReqDto.getIdCursor() : -1L;
    int size = com.exciting.vvue.common.paging.PageSize.checked(pagingReqDto.getSize());
    return scheduleService.getAllSchedule(married, idCursor, size);
  }
}