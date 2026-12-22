package com.exciting.vvue.cycle;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class CycleSchemaTest {
  @Container static final MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0.33");

  @Test void upgradeAndRestart() {
    var ds = new DriverManagerDataSource(mysql.getJdbcUrl(),mysql.getUsername(),mysql.getPassword());
    var db = new JdbcTemplate(ds);
    db.execute("CREATE TABLE user(id bigint primary key)");
    db.update("INSERT INTO user VALUES (1),(2),(3)");
    new ResourceDatabasePopulator(new ClassPathResource("db/migration/V27__calendar_dates.sql")).execute(ds);
    db.update("INSERT INTO cycle_setting VALUES(3,11,31,4,false,true)");
    db.update("INSERT INTO cycle_record VALUES(3,'2026-12-01','2026-12-04')");
    db.update("INSERT INTO cycle_sharing(owner_id,link_id,confirmed,share_actual,share_periods,share_fertile,share_ovulation) VALUES(3,5,true,false,true,false,false)");
    new ResourceDatabasePopulator(new ClassPathResource("db/migration/V26__private_cycle.sql")).execute(ds);
    var store = new CycleStore(db);
    var schema = new CycleSchema(db,store,Jackson2ObjectMapperBuilder.json().build());
    db.update("INSERT INTO private_cycle VALUES(1,7,?)","""
        {"revision":7,"records":[{"start":"2026-12-24","end":"2026-12-28"},{"start":"2027-01-23"}],
         "plan":{"anchor":"2027-01-23","interval":31,"duration":5},"link":3,
         "share":{"periods":true},"confirmed":true,
         "hold":{"plan":{"anchor":"2026-12-24","interval":28,"duration":5},"through":"2027-01-25"}}
        """);
    db.update("INSERT INTO private_cycle VALUES(2,1,'{}')");
    assertThrows(IllegalStateException.class,schema::initialize);
    assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM private_cycle",Integer.class));
    db.update("UPDATE private_cycle SET payload=? WHERE owner_id=2","""
        {"revision":1,"records":[],"plan":{"interval":28,"duration":5},"link":3,"share":{"actual":true}}
        """);
    schema.initialize();
    db.execute("ALTER TABLE private_cycle_v26_backup RENAME TO private_cycle_v26_pending");
    schema.initialize();
    schema.initialize();
    var s = store.load(1);
    assertEquals(7,s.revision());
    assertEquals(2,s.records().size());
    assertNull(s.records().getLast().end());
    assertEquals(new CycleController.Automatic(false,true),s.automatic());
    assertEquals(new CycleController.Share(false,true,false,false),s.consent(3L));
    assertNull(store.load(2).consent(3L));
    assertEquals(28,s.published(LocalDate.parse("2027-01-25")).interval());
    assertEquals(31,s.published(LocalDate.parse("2027-01-26")).interval());
    assertFalse(store.save(1,s));
    assertNull(store.loadDisplay(3));
    assertEquals(11,store.load(3).revision());
    assertEquals(31,store.load(3).plan().interval());
    assertEquals(LocalDate.parse("2026-12-01"),store.load(3).records().getFirst().start());
    assertEquals(new CycleController.Share(false,true,false,false),store.load(3).consent(5L));
    assertNull(store.loadDisplay(1));
    var display = new CycleController.Display(true,false,true,true,false);
    assertTrue(store.saveDisplay(1,7,display));
    schema.initialize();
    assertEquals(display,new CycleStore(db).loadDisplay(1));
    assertEquals(s.hold(),store.load(1).hold());
    assertEquals(s.share(),store.load(1).share());
    var bounds = new CycleController.Plan(LocalDate.parse("2026-12-24"),34,5,true,25,34);
    var held = new CycleController.Hold(bounds,LocalDate.parse("2027-01-31"));
    assertTrue(store.save(1,new CycleController.State(9,s.records(),s.plan(),s.link(),
        s.share(),held,s.confirmed(),s.automatic())));
    schema.initialize();
    assertEquals(held,new CycleStore(db).load(1).hold());
    db.update("DELETE FROM user");
    for (String table : new String[]{"cycle_setting","cycle_record","cycle_sharing","private_cycle_v26_backup"})
      assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class));
  }
}
