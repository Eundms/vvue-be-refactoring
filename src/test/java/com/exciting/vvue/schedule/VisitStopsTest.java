package com.exciting.vvue.schedule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.exciting.vvue.married.model.Married;
import com.exciting.vvue.schedule.dto.req.ScheduleReqDto;
import com.exciting.vvue.schedule.dto.res.ScheduleResDto;
import com.exciting.vvue.schedule.model.PlannedStop;
import com.exciting.vvue.schedule.model.RepeatCycle;
import com.exciting.vvue.schedule.model.Schedule;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class VisitStopsTest {
  @ParameterizedTest
  @EnumSource(RepeatCycle.class)
  void onlyRepeatingVisitsOverrideTheCurrentItinerary(RepeatCycle cycle) {
    LocalDate date = LocalDate.of(2026, 12, 6);
    var current = List.of(new PlannedStop("식당", null, null), new PlannedStop("음악감상실", null, null));
    var previous = List.of(new PlannedStop("LP 바", null, null));
    var request = mock(ScheduleReqDto.class);
    when(request.getRepeatCycle()).thenReturn(cycle);
    when(request.getScheduleDate()).thenReturn(date);
    when(request.getPlannedStops()).thenReturn(current);
    var schedule = Schedule.from(request, mock(Married.class));
    schedule.planVisit(date, previous);
    var visit = ScheduleResDto.forVisit(schedule, date);
    var expected = cycle == RepeatCycle.NONREPEAT ? current : previous;
    assertThat(visit.getPlannedStops()).isEqualTo(expected);
    assertThat(visit.getPlannedPlaces()).containsExactlyElementsOf(expected.stream().map(PlannedStop::name).toList());
    assertThat(schedule.occurrenceFor(date).getStops()).isEqualTo(previous);
  }
}
