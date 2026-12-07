package com.exciting.vvue.schedule.model;

import com.exciting.vvue.common.persistence.CalendarDateJdbcType;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.LocalDate;
import org.hibernate.annotations.JdbcType;

@Embeddable
public record ScheduleRule(
    @JdbcType(CalendarDateJdbcType.class) LocalDate effectiveFrom,
    @JdbcType(CalendarDateJdbcType.class) LocalDate effectiveUntil,
    @Enumerated(EnumType.STRING) RepeatCycle frequency) {
}
