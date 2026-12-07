package com.exciting.vvue.memory.model;

public enum DayMood {
  LOVE, JOY, CALM, MOVED, AFFECTION, GRATEFUL, SUPPORTED, PLAYFUL, LONGING, SAD, HURT, SORRY, NONE;

  public static DayMood stored(DayMood mood) {
    return mood == NONE ? null : mood;
  }
}
