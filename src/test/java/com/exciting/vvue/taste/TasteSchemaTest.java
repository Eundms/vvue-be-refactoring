package com.exciting.vvue.taste;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@DataJpaTest(properties = {"spring.jpa.hibernate.ddl-auto=update", "spring.jpa.show-sql=false"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class TasteSchemaTest {
  @Container static final MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0.33");

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", mysql::getJdbcUrl);
    registry.add("spring.datasource.username", mysql::getUsername);
    registry.add("spring.datasource.password", mysql::getPassword);
  }

  @Autowired JdbcTemplate db;

  @Test
  void hibernateAndMigrationProtectTheSameVersionKeysAndUnlinks() {
    assertKeys();
    db.update("insert into user (id,nickname) values(1,'달')");
    for (String table : new String[]{"taste_answer_item","taste_answer","taste_round",
        "taste_option","taste_question_version"}) db.execute("drop table " + table);
    var migration = new ResourceDatabasePopulator(
        new ClassPathResource("db/migration/V23__taste_notes.sql"));
    migration.execute(db.getDataSource());
    migration.execute(db.getDataSource());
    assertKeys();
    assertThat(db.queryForObject("select nickname from user where id=1", String.class)).isEqualTo("달");
  }

  private void assertKeys() {
    assertThat(db.queryForList("""
        select concat(table_name,'.',column_name) from information_schema.columns
        where table_schema=database() and table_name like 'taste_%' and is_nullable='YES'
        """, String.class)).containsExactlyInAnyOrder("taste_option.scale_value", "taste_round.revealed_at",
        "taste_answer.deleted_at", "taste_answer_item.rank_no");
    assertThat(db.queryForList("""
        select constraint_name from information_schema.table_constraints
        where table_schema=database() and table_name like 'taste_%' and constraint_type='UNIQUE'
        """, String.class)).containsExactlyInAnyOrder("uq_taste_revision", "uq_taste_version_code",
        "uq_taste_display", "uq_taste_scale", "uq_taste_slot", "uq_taste_question",
        "uq_taste_round_version", "uq_taste_author", "uq_taste_answer_version", "uq_taste_rank");
    assertThat(db.queryForList("""
        select concat(constraint_name,':', group_concat(column_name order by ordinal_position))
        from information_schema.key_column_usage
        where table_schema=database() and referenced_table_name is not null and table_name like 'taste_%'
        group by constraint_name
        """, String.class)).containsExactlyInAnyOrder(
        "fk_taste_option_version:version_id", "fk_taste_couple:married_id",
        "fk_taste_author:author_id", "fk_taste_question:version_id,question_code",
        "fk_taste_round:round_id,version_id", "fk_taste_option:version_id,option_code",
        "fk_taste_answer:answer_id,version_id");
    assertThat(db.queryForList("""
        select constraint_name from information_schema.referential_constraints
        where constraint_schema=database() and table_name like 'taste_%' and delete_rule='CASCADE'
        """, String.class)).containsExactlyInAnyOrder("fk_taste_couple","fk_taste_round","fk_taste_answer");
  }
}
