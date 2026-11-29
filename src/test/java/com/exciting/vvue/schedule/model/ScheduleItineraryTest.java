package com.exciting.vvue.schedule.model;

import com.exciting.vvue.married.model.Married;
import com.exciting.vvue.schedule.dto.req.ScheduleReqDto;
import com.exciting.vvue.schedule.dto.res.ScheduleResDto;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ScheduleItineraryTest {
  private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());

  private ScheduleReqDto request(String extra) throws Exception {
    return mapper.readValue("{\"scheduleDate\":\"2026-11-29\",\"scheduleName\":\"산책\","
        + "\"repeatCycle\":\"NONREPEAT\"" + extra + "}", ScheduleReqDto.class);
  }

  @Test
  void editsKeepTheOrderAndOmittedPlacesPreserveThePlan() throws Exception {
    Married couple = Married.builder().id(1L).build();
    Schedule schedule = Schedule.from(request(",\"plannedPlaces\":[\" 서울숲 \",\"성수 카페\"]"), couple);
    assertThat(ScheduleResDto.from(schedule).getPlannedPlaces()).containsExactly("서울숲", "성수 카페");
    schedule.updateSchedule(request(",\"plannedPlaces\":[\"성수 카페\",\"서울숲\"]"));
    schedule.updateSchedule(request(""));
    assertThat(ScheduleResDto.from(schedule).getPlannedPlaces()).containsExactly("성수 카페", "서울숲");
    schedule.updateSchedule(request(",\"plannedPlaces\":[]"));
    assertThat(ScheduleResDto.from(schedule).getPlannedPlaces()).isEmpty();
  }

  @Test
  void oldSchedulesStartWithAnEmptyPlan() throws Exception {
    Schedule old = Schedule.from(request(""), Married.builder().id(2L).build());
    assertThat(ScheduleResDto.from(old).getPlannedPlaces()).isEmpty();
  }
}
