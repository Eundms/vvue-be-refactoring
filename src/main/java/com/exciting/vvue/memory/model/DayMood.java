package com.exciting.vvue.memory.model;

public enum DayMood {
  LOVE, JOY, CALM, MOVED, SAD, NONE;

  public static DayMood stored(DayMood mood) {
    return mood == NONE ? null : mood;
  }
}
