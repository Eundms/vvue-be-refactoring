package com.exciting.vvue.cycle.repository;

import com.exciting.vvue.cycle.domain.CycleDisplay;
import com.exciting.vvue.cycle.domain.CyclePlan;
import com.exciting.vvue.cycle.domain.CycleRecord;
import com.exciting.vvue.cycle.domain.CycleSettings;
import com.exciting.vvue.cycle.domain.CycleSettings.Automatic;
import com.exciting.vvue.cycle.domain.CycleSharing;
import com.exciting.vvue.cycle.domain.CycleSharing.Hold;
import com.exciting.vvue.cycle.domain.CycleState;

import java.time.LocalDate;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class CycleRepository {
  private final JdbcTemplate jdbc;

  private List<CycleRecord> records(long owner) {
    return jdbc.query("SELECT start_date,end_date FROM cycle_record WHERE owner_id=? ORDER BY start_date",
        (rs,i) -> new CycleRecord(rs.getObject(1,LocalDate.class),rs.getObject(2,LocalDate.class)),owner);
  }

  public CycleState load(long owner) {
    var dates = records(owner);
    return jdbc.query("""
        SELECT s.*,p.link_id,p.confirmed,p.share_actual,p.share_periods,p.share_ovulation,
               p.share_fertile,p.held_anchor,p.held_interval,p.held_duration,p.held_variable,p.held_shortest,p.held_longest,p.hold_through
          FROM cycle_setting s LEFT JOIN cycle_sharing p ON p.owner_id=s.owner_id
         WHERE s.owner_id=?
        """, (rs,i) -> {
      Long link = rs.getObject("link_id",Long.class);
      var share = link == null ? null : new CycleSharing(rs.getBoolean("share_actual"),rs.getBoolean("share_periods"),
          rs.getBoolean("share_ovulation"),rs.getBoolean("share_fertile"));
      var through = rs.getObject("hold_through",LocalDate.class);
      var hold = through == null ? null : new Hold(new CyclePlan(rs.getObject("held_anchor",LocalDate.class),
          rs.getInt("held_interval"),rs.getInt("held_duration"),rs.getBoolean("held_variable"),
          rs.getObject("held_shortest",Integer.class),rs.getObject("held_longest",Integer.class)),through);
      var settings = new CycleSettings(rs.getInt("interval_days"), rs.getInt("duration_days"),
          new Automatic(rs.getBoolean("auto_interval"), rs.getBoolean("auto_duration")));
      return new CycleState(rs.getLong("revision"), dates, settings, link, share, hold,
          rs.getBoolean("confirmed"));
    },owner).stream().findFirst().orElseGet(CycleState::empty);
  }

  public CycleDisplay loadDisplay(long owner) {
    return jdbc.query("""
        SELECT display_enabled,display_actual,display_periods,display_fertile,display_ovulation
          FROM cycle_setting WHERE owner_id=? AND display_enabled IS NOT NULL
        """, (rs,i) -> new CycleDisplay(rs.getBoolean(1),rs.getBoolean(2),rs.getBoolean(3),
            rs.getBoolean(4),rs.getBoolean(5)),owner).stream().findFirst().orElse(null);
  }

  public boolean saveDisplay(long owner, long revision, CycleDisplay display) {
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

  private void setDisplay(long owner, CycleDisplay display) {
    jdbc.update("""
        UPDATE cycle_setting SET display_enabled=?,display_actual=?,display_periods=?,
            display_fertile=?,display_ovulation=? WHERE owner_id=?
        """,display.enabled(),display.actual(),display.periods(),display.fertile(),display.ovulation(),owner);
  }

  public boolean save(long owner, CycleState state, CycleDisplay display) {
    if (state.revision() == 1) {
      try {
        insert(owner,state);
      } catch (DuplicateKeyException conflict) {
        return false;
      }
    } else if (jdbc.update("""
        UPDATE cycle_setting SET revision=?,interval_days=?,duration_days=?,auto_interval=?,auto_duration=?
         WHERE owner_id=? AND revision=?
        """,state.revision(),state.settings().interval(),state.settings().duration(),state.settings().automatic().interval(),
        state.settings().automatic().duration(),owner,state.revision()-1) != 1) return false;
    sync(owner,state);
    if (display != null) setDisplay(owner, display);
    return true;
  }

  void importLegacy(long owner, CycleState state) {
    insert(owner,state);
    sync(owner,state);
  }

  private void insert(long owner, CycleState state) {
    jdbc.update("""
        INSERT INTO cycle_setting(owner_id,revision,interval_days,duration_days,auto_interval,auto_duration)
        VALUES (?,?,?,?,?,?)
        """,owner,state.revision(),state.settings().interval(),state.settings().duration(),
        state.settings().automatic().interval(),state.settings().automatic().duration());
  }

  private void sync(long owner, CycleState state) {
    var existing = records(owner).stream().collect(Collectors.toMap(CycleRecord::start,Function.identity()));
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
