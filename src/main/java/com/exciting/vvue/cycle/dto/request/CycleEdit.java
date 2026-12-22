package com.exciting.vvue.cycle.dto.request;

import com.exciting.vvue.cycle.domain.CycleDisplay;
import com.exciting.vvue.cycle.domain.CycleRecord;
import com.exciting.vvue.cycle.domain.CycleSettings;
import com.exciting.vvue.cycle.domain.CycleSettings.Automatic;
import com.exciting.vvue.cycle.domain.CycleSharing;
import java.time.LocalDate;
import java.util.List;

public record CycleEdit(long owner, long revision, List<CycleRecord> records, int interval,
                        int duration, Long link, CycleSharing share, Automatic automatic,
                        CycleDisplay display) {
  public CycleEdit(long owner, long revision, List<CycleRecord> records, int interval, int duration,
                   Long link, CycleSharing share, Automatic automatic) {
    this(owner, revision, records, interval, duration, link, share, automatic, null);
  }

  public boolean valid(LocalDate today) {
    return (display == null || display.valid())
        && CycleSettings.validDays(interval, duration)
        && CycleRecord.validTimeline(records, today)
        && (share == null || share.validFor(link));
  }
}
