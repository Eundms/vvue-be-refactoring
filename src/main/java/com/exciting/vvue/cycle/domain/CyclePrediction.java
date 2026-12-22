package com.exciting.vvue.cycle.domain;

import java.time.LocalDate;
import java.util.List;

// Only authorised dates cross the domain boundary. Null means not shared.
public record CyclePrediction(List<CycleRecord> actual, List<CycleRecord> periods,
                              List<LocalDate> ovulation, List<CycleRecord> fertile,
                              CycleRecord startRange, CycleRecord ovulationRange,
                              CycleRecord fertileRange) {}
