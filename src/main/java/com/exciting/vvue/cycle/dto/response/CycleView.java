package com.exciting.vvue.cycle.dto.response;

import com.exciting.vvue.cycle.domain.CycleDisplay;
import com.exciting.vvue.cycle.domain.CycleHistory;
import com.exciting.vvue.cycle.domain.CyclePrediction;
import com.exciting.vvue.cycle.domain.CycleRecord;
import com.exciting.vvue.cycle.domain.CycleSettings.Automatic;
import com.exciting.vvue.cycle.domain.CycleSharing;
import com.exciting.vvue.cycle.domain.CycleState;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDate;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record CycleView(long viewer, Long link,
                        @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate today,
                        Mine mine, Layer personal, Layer partner, CycleHistory history) {
  public record Mine(long owner, long revision, List<CycleRecord> records, int interval,
                     int duration, Long link, CycleSharing share, Automatic automatic,
                     @JsonInclude(JsonInclude.Include.ALWAYS) CycleDisplay display) {
    public static Mine from(long owner, Long link, CycleState state, CycleDisplay display) {
      var settings = state.settings();
      return new Mine(owner, state.revision(), state.records(), settings.interval(),
          settings.duration(), link, state.consent(link), settings.automatic(), display);
    }
  }

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Layer(List<CycleRecord> actual, List<CycleRecord> periods, List<String> ovulation,
                      List<CycleRecord> fertile, CycleRecord startRange, CycleRecord ovulationRange,
                      CycleRecord fertileRange) {
    public static Layer from(CyclePrediction prediction) {
      if (prediction == null) return null;
      var dates = prediction.ovulation();
      return new Layer(prediction.actual(), prediction.periods(),
          dates == null ? null : dates.stream().map(LocalDate::toString).toList(),
          prediction.fertile(), prediction.startRange(), prediction.ovulationRange(),
          prediction.fertileRange());
    }
  }
}
