package com.exciting.vvue.cycle.repository;

import com.exciting.vvue.cycle.domain.CyclePlan;
import com.exciting.vvue.cycle.domain.CycleRecord;
import com.exciting.vvue.cycle.domain.CycleSettings;
import com.exciting.vvue.cycle.domain.CycleSettings.Automatic;
import com.exciting.vvue.cycle.domain.CycleSharing;
import com.exciting.vvue.cycle.domain.CycleSharing.Hold;
import com.exciting.vvue.cycle.domain.CycleState;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import java.time.LocalDate;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.DependsOn;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@DependsOn("entityManagerFactory")
@RequiredArgsConstructor
class CycleSchema {
  private final JdbcTemplate jdbc;
  private final CycleRepository store;
  private final ObjectMapper mapper;

  private boolean exists(String table) {
    return Boolean.TRUE.equals(jdbc.execute((ConnectionCallback<Boolean>) c -> {
      var meta = c.getMetaData();
      try (var rows = meta.getTables(c.getCatalog(),c.getSchema(),"%",new String[]{"TABLE","BASE TABLE"})) {
        while (rows.next()) if (table.equalsIgnoreCase(rows.getString("TABLE_NAME"))) return true;
        return false;
      }
    }));
  }

  @PostConstruct
  void initialize() {
    var ds = Objects.requireNonNull(jdbc.getDataSource());
    new ResourceDatabasePopulator(new ClassPathResource("db/migration/V27__calendar_dates.sql")).execute(ds);
    // V28 is a single atomic ALTER on MySQL. Older rows have no device preference yet.
    var columns = jdbc.query("SELECT * FROM cycle_setting WHERE 1=0", rs -> {
      var names = new java.util.TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
      var meta = rs.getMetaData();
      for (int i=1; i<=meta.getColumnCount(); i++) names.add(meta.getColumnName(i));
      return names;
    });
    if (!columns.contains("display_enabled")) {
      if (Boolean.TRUE.equals(jdbc.execute((ConnectionCallback<Boolean>) c ->
          c.getMetaData().getDatabaseProductName().equals("MySQL")))) {
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V28__calendar_display.sql")).execute(ds);
      } else {
        // H2 does not accept multiple ADD COLUMN clauses in one statement.
        for (String key : java.util.List.of("actual","periods","fertile","ovulation"))
          jdbc.execute("ALTER TABLE cycle_setting ADD COLUMN IF NOT EXISTS display_" + key
              + " BOOLEAN NOT NULL DEFAULT TRUE");
        jdbc.execute("ALTER TABLE cycle_setting ADD COLUMN IF NOT EXISTS display_enabled BOOLEAN NULL");
      }
    }
    boolean hasBounds = jdbc.query("SELECT * FROM cycle_sharing WHERE 1=0", rs -> {
      var meta = rs.getMetaData();
      for (int i=1; i<=meta.getColumnCount(); i++)
        if ("held_longest".equalsIgnoreCase(meta.getColumnName(i))) return true;
      return false;
    });
    if (!hasBounds) {
      if (Boolean.TRUE.equals(jdbc.execute((ConnectionCallback<Boolean>) c ->
          c.getMetaData().getDatabaseProductName().equals("MySQL")))) {
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V29__calendar_window.sql")).execute(ds);
      } else {
        jdbc.execute("ALTER TABLE cycle_sharing ADD COLUMN IF NOT EXISTS held_shortest INT NULL");
        jdbc.execute("ALTER TABLE cycle_sharing ADD COLUMN IF NOT EXISTS held_longest INT NULL");
      }
    }
    boolean legacy = exists("private_cycle");
    boolean pending = exists("private_cycle_v26_pending");
    if (!legacy && !pending) return;
    if ((legacy && pending) || exists("private_cycle_v26_backup")) throw invalid();
    if (legacy) {
      jdbc.query("SELECT revision,payload FROM private_cycle", rs -> {
        decode(rs.getLong(1),rs.getString(2));
      });
      // The metadata lock drains in-flight legacy writes before the final read.
      jdbc.execute("ALTER TABLE private_cycle RENAME TO private_cycle_v26_pending");
    }
    var tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
    try {
      tx.executeWithoutResult(status ->
          jdbc.query("SELECT owner_id,revision,payload FROM private_cycle_v26_pending FOR UPDATE",rs -> {
            long owner = rs.getLong(1);
            var state = decode(rs.getLong(2),rs.getString(3));
            // A restart between commit and rename must only verify the previous import.
            if (store.load(owner).revision() == 0) store.importLegacy(owner,state);
            if (!state.equals(store.load(owner))) throw invalid();
          }));
    } catch (RuntimeException failure) {
      if (legacy && jdbc.queryForObject("SELECT COUNT(*) FROM cycle_setting",Long.class) == 0)
        jdbc.execute("ALTER TABLE private_cycle_v26_pending RENAME TO private_cycle");
      throw failure;
    }
    jdbc.execute("ALTER TABLE private_cycle_v26_pending RENAME TO private_cycle_v26_backup");
  }

  // V26 alone persisted an anchor and omitted some automatic mode flags.
  private record LegacyState(long revision, java.util.List<CycleRecord> records, CyclePlan plan,
                             Long link, CycleSharing share, Hold hold, boolean confirmed,
                             Automatic automatic) {}

  private CycleState decode(long revision, String payload) {
    try {
      var s = mapper.readValue(payload, LegacyState.class);
      if (s == null || revision < 1 || revision != s.revision() || s.records() == null || s.plan() == null ||
          s.plan().interval() < 15 || s.plan().interval() > 365 || s.plan().duration() < 1 ||
          s.plan().duration() > 364 || s.plan().variable()) throw invalid();
      LocalDate previous = LocalDate.of(1899,12,31);
      for (var p : s.records()) {
        if (p == null || p.start() == null || !p.start().isAfter(previous)
            || (p.end() != null && p.end().isBefore(p.start()))) throw invalid();
        previous = p.end() == null ? LocalDate.MAX : p.end();
      }
      if (!Objects.equals(s.plan().anchor(),s.records().isEmpty() ? null : s.records().getLast().start()))
        throw invalid();
      if (s.hold() != null && (s.share() == null || s.hold().through() == null ||
          s.hold().plan() == null || s.hold().plan().interval() < 15 || s.hold().plan().duration() < 1))
        throw invalid();
      if (s.share() != null && s.link() == null) throw invalid();
      var plan = s.plan();
      var automatic = s.automatic() == null
          ? new Automatic(plan.interval() == 28, plan.duration() == 5) : s.automatic();
      var settings = new CycleSettings(plan.interval(), plan.duration(), automatic);
      return new CycleState(revision, s.records(), settings, s.share() == null ? null : s.link(),
          s.share(), s.hold(), s.share() != null && s.confirmed());
    } catch (JsonProcessingException failure) {
      throw invalid();
    }
  }

  private IllegalStateException invalid() {
    return new IllegalStateException("Calendar migration verification failed");
  }
}
