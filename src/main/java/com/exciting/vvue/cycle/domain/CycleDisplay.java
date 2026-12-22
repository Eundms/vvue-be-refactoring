package com.exciting.vvue.cycle.domain;

public record CycleDisplay(boolean enabled, boolean actual, boolean periods,
                           boolean fertile, boolean ovulation) {
  public boolean valid() {
    return !enabled || actual || periods || fertile || ovulation;
  }
}
