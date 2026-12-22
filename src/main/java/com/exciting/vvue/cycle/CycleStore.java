package com.exciting.vvue.cycle;

import static com.exciting.vvue.cycle.CycleController.*;

import java.time.LocalDate;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@RequiredArgsConstructor
class CycleStore {
  private final JdbcTemplate jdbc;

  private List<Period> records(long owner) {
    return jdbc.query("SELECT start_date,end_date FROM cycle_record WHERE owner_id=? ORDER BY start_date",
        (rs,i) -> new Period(rs.getObject(1,LocalDate.class),rs.getObject(2,LocalDate.class)),owner);
  }

  State load(long owner) {
    var dates = records(owner);
    return jdbc.query("""
        SELECT s.*,p.link_id,p.confirmed,p.share_actual,p.share_periods,p.share_ovulation,
               p.share_fertile,p.held_anchor,p.held_interval,p.held_duration,p.held_variable,p.held_shortest,p.held_longest,p.hold_through
          FROM cycle_setting s LEFT JOIN cycle_sharing p ON p.owner_id=s.owner_id
         WHERE s.owner_id=?
        """, (rs,i) -> {
      Long link = rs.getObject("link_id",Long.class);
      var share = link == null ? null : new Share(rs.getBoolean("share_actual"),rs.getBoolean("share_periods"),
          rs.getBoolean("share_ovulation"),rs.getBoolean("share_fertile"));
      var through = rs.getObject("hold_through",LocalDate.class);
      var hold = through == null ? null : new Hold(new Plan(rs.getObject("held_anchor",LocalDate.class),
          rs.getInt("held_interval"),rs.getInt("held_duration"),rs.getBoolean("held_variable"),
          rs.getObject("held_shortest",Integer.class),rs.getObject("held_longest",Integer.class)),through);
      var plan = new Plan(dates.isEmpty() ? null : dates.getLast().start(),
          rs.getInt("interval_days"),rs.getInt("duration_days"));
      return new State(rs.getLong("revision"),dates,plan,link,share,hold,rs.getBoolean("confirmed"),
          new Automatic(rs.getBoolean("auto_interval"),rs.getBoolean("auto_duration")));
    },owner).stream().findFirst().orElseGet(State::empty);
  }

  Display loadDisplay(long owner) {
    return jdbc.query("""
        SELECT display_enabled,display_actual,display_periods,display_fertile,display_ovulation
          FROM cycle_setting WHERE owner_id=? AND display_enabled IS NOT NULL
        """, (rs,i) -> new Display(rs.getBoolean(1),rs.getBoolean(2),rs.getBoolean(3),
            rs.getBoolean(4),rs.getBoolean(5)),owner).stream().findFirst().orElse(null);
  }

  @Transactional
  boolean saveDisplay(long owner, long revision, Display display) {
    if (revision == 0) {
      try {
        jdbc.update("""
            INSERT INTO cycle_setting(owner_id,revision,interval_days,duration_days,auto_interval,auto_duration)
            VALUES (?,1,28,5,TRUE,TRUE)
            """,owner);
      } catch (DuplicateKeyException conflict) {
        return false;
      }
    } else if (jdbc.update("UPDATE cycle_setting SET revision=revision+1 WHERE owner_id=? AND revision=?",
        owner,revision) != 1) return false;
    setDisplay(owner,display);
    return true;
  }

  void setDisplay(long owner, Display display) {
    jdbc.update("""
        UPDATE cycle_setting SET display_enabled=?,display_actual=?,display_periods=?,
            display_fertile=?,display_ovulation=? WHERE owner_id=?
        """,display.enabled(),display.actual(),display.periods(),display.fertile(),display.ovulation(),owner);
  }

  @Transactional
  boolean save(long owner, State state) {
    if (state.revision() == 1) {
      try {
        insert(owner,state);
      } catch (DuplicateKeyException conflict) {
        return false;
      }
    } else if (jdbc.update("""
        UPDATE cycle_setting SET revision=?,interval_days=?,duration_days=?,auto_interval=?,auto_duration=?
         WHERE owner_id=? AND revision=?
        """,state.revision(),state.plan().interval(),state.plan().duration(),state.automatic().interval(),
        state.automatic().duration(),owner,state.revision()-1) != 1) return false;
    sync(owner,state);
    return true;
  }

  void importLegacy(long owner, State state) {
    insert(owner,state);
    sync(owner,state);
  }

  private void insert(long owner, State state) {
    jdbc.update("""
        INSERT INTO cycle_setting(owner_id,revision,interval_days,duration_days,auto_interval,auto_duration)
        VALUES (?,?,?,?,?,?)
        """,owner,state.revision(),state.plan().interval(),state.plan().duration(),
        state.automatic().interval(),state.automatic().duration());
  }

  private void sync(long owner, State state) {
    var existing = records(owner).stream().collect(Collectors.toMap(Period::start,Function.identity()));
    for (var date : state.records()) {
      var old = existing.remove(date.start());
      if (old == null) {
        jdbc.update("INSERT INTO cycle_record(owner_id,start_date,end_date) VALUES (?,?,?)",
            owner,date.start(),date.end());
      } else if (!date.equals(old)) {
        jdbc.update("UPDATE cycle_record SET end_date=? WHERE owner_id=? AND start_date=?",
            date.end(),owner,date.start());
      }
    }
    for (var start : existing.keySet())
      jdbc.update("DELETE FROM cycle_record WHERE owner_id=? AND start_date=?",owner,start);

    jdbc.update("DELETE FROM cycle_sharing WHERE owner_id=?",owner);
    var share = state.share();
    if (share == null) return;
    var held = state.hold() == null ? null : state.hold().plan();
    jdbc.update("""
        INSERT INTO cycle_sharing(owner_id,link_id,confirmed,share_actual,share_periods,share_ovulation,
            share_fertile,held_anchor,held_interval,held_duration,held_variable,held_shortest,held_longest,hold_through)
        VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)
        """,owner,state.link(),state.confirmed(),share.actual(),share.periods(),share.ovulation(),
        share.fertile(),held == null ? null : held.anchor(),held == null ? null : held.interval(),
        held == null ? null : held.duration(),held == null ? null : held.variable(),
        held == null ? null : held.shortest(),held == null ? null : held.longest(),
        held == null ? null : state.hold().through());
  }
}
