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
    db.update("INSERT INTO user VALUES (1),(2)");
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
    db.update("DELETE FROM user");
    for (String table : new String[]{"cycle_setting","cycle_record","cycle_sharing","private_cycle_v26_backup"})
      assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class));
  }
}
