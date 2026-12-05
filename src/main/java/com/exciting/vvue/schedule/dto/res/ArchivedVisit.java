package com.exciting.vvue.schedule.dto.res;

import java.time.LocalDate;

public record ArchivedVisit(Long memoryId, String scheduleName, LocalDate date) {}
