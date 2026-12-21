package com.exciting.vvue.cycle;

import static org.junit.jupiter.api.Assertions.*;

import com.exciting.vvue.picture.model.Picture;
import com.exciting.vvue.user.model.User;
import org.hibernate.cfg.Configuration;
import org.hibernate.cfg.JdbcSettings;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

class CycleSchemaTest {
  @Test
  void ddlAutoProvisionsTableAndDeletesRecordsWithOwner() {
    try (var ds = new SingleConnectionDataSource("jdbc:h2:mem:;MODE=MySQL;NON_KEYWORDS=USER", true)) {
      var configuration = new Configuration()
          .addAnnotatedClass(Picture.class)
          .addAnnotatedClass(User.class)
          .addAnnotatedClass(CycleSchema.class)
          .setProperty("hibernate.hbm2ddl.auto", "update")
          .setProperty("hibernate.hbm2ddl.halt_on_error", "true");
      configuration.getProperties().put(JdbcSettings.JAKARTA_NON_JTA_DATASOURCE, ds);
      try (var ignored = configuration.buildSessionFactory()) {
        var db = new JdbcTemplate(ds);
        db.update("insert into user(id,nickname) values (1,'test')");
        db.update("insert into private_cycle(owner_id,revision,payload) values (1,1,'{}')");
        db.update("delete from user where id=1");
        assertEquals(0, db.queryForObject("select count(*) from private_cycle", Integer.class));
      }
    }
  }
}
