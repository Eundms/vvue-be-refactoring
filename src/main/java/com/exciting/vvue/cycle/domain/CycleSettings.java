package com.exciting.vvue.cycle.domain;

public record CycleSettings(int interval, int duration, Automatic automatic) {
  public record Automatic(boolean interval, boolean duration) {
    public static final Automatic BOTH = new Automatic(true, true);
    public static final Automatic NEITHER = new Automatic(false, false);
  }

  public static final CycleSettings DEFAULT = new CycleSettings(28, 5, Automatic.BOTH);

  public static boolean validDays(int interval, int duration) {
    return interval >= 15 && interval <= 365 && duration >= 1 && duration <= 364;
  }

  public CycleSettings change(int newInterval, int newDuration, Automatic modes) {
    // Older clients omit the modes. Only changed values become manual overrides.
    if (modes == null) {
      modes = new Automatic(automatic.interval && newInterval == interval,
          automatic.duration && newDuration == duration);
    }
    return new CycleSettings(newInterval, newDuration, modes);
  }

  boolean accepts(CycleHistory history, CycleSettings previous) {
    if (automatic.duration) return true;
    int activeInterval = automatic.interval && history.interval() > 0 ? history.interval() : interval;
    // A new record can temporarily invalidate an existing manual duration.
    boolean unchanged = previous.duration == duration && !previous.automatic.duration;
    return duration < activeInterval || (unchanged && automatic.interval && history.cycles() > 0);
  }
}
