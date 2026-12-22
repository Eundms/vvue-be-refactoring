package com.exciting.vvue.cycle.dto.request;

import com.exciting.vvue.cycle.domain.CycleDisplay;

public record DisplayEdit(long owner, long revision, Long link, CycleDisplay display) {
  public boolean valid() {
    return revision >= 0 && display != null && display.valid();
  }
}
