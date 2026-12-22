package com.exciting.vvue.cycle.domain;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDate;
import java.util.List;

public record CycleRecord(
    @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate start,
    @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate end) {

  public static boolean validTimeline(List<CycleRecord> records, LocalDate today) {
    if (records == null || records.size() > 2000) return false;
    LocalDate previous = LocalDate.of(1899, 12, 31);
    for (var record : records) {
      if (record == null || record.start == null || !record.start.isAfter(previous)) return false;
      previous = record.end == null ? today : record.end;
      if (previous.isBefore(record.start) || previous.isAfter(today)) return false;
    }
    return true;
  }
}
