package com.exciting.vvue.bucket;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.exciting.vvue.auth.AuthContext;
import com.exciting.vvue.notification.NotificationController;
import com.exciting.vvue.notification.NotificationStreams;
import com.exciting.vvue.notification.NotificationService;
import com.exciting.vvue.common.stream.StreamCapacity;
import com.exciting.vvue.common.resolver.AuthenticatedUserArgumentResolver;
import java.time.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.*;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.*;

@ActiveProfiles("test")
@DataJpaTest(properties = {"spring.jpa.hibernate.ddl-auto=create", "spring.jpa.show-sql=false"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({BucketService.class, NotificationStreams.class, StreamCapacity.class})
@Testcontainers
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class BucketTest {
  @Container static final MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0.33");
  @DynamicPropertySource static void config(DynamicPropertyRegistry r) {
    r.add("spring.datasource.url", mysql::getJdbcUrl);
    r.add("spring.datasource.username", mysql::getUsername);
    r.add("spring.datasource.password", mysql::getPassword);
  }

  @Autowired BucketService service;
  @Autowired NotificationStreams streams;
  @Autowired JdbcTemplate db;
  @MockitoBean Clock clock;
  @AfterEach void clear() { AuthContext.clear(); }

  @Test void twoPeopleShareOnlyTheirOwnList() throws Exception {
    org.mockito.Mockito.when(clock.instant()).thenReturn(Instant.parse("2026-12-21T15:01:00Z"));
    org.mockito.Mockito.when(clock.getZone()).thenReturn(ZoneId.of("Asia/Seoul"));
    var mvc = MockMvcBuilders.standaloneSetup(new BucketController(service),
            new NotificationController(org.mockito.Mockito.mock(NotificationService.class), streams))
        .setCustomArgumentResolvers(new AuthenticatedUserArgumentResolver()).build();
    db.update("insert into user(id,nickname) values(1,'지우'),(2,'민서'),(3,'가'),(4,'나'),(5,'다')");
    db.update("insert into married(id,first_id,second_id) values(1,1,2),(2,3,4)");
    AuthContext.setUserId(3L);
    var outside = mvc.perform(get("/notify/stream")).andReturn().getResponse();
    AuthContext.setUserId(2L);
    var partner = mvc.perform(get("/notify/stream")).andReturn().getResponse();
    AuthContext.setUserId(1L);
    var own = mvc.perform(get("/notify/stream")).andReturn().getResponse();
    mvc.perform(post("/bucket").contentType("application/json").content("{\"coupleId\":1,\"title\":\"   \"}"))
        .andExpect(status().isBadRequest());
    mvc.perform(post("/bucket").contentType("application/json").content("{\"coupleId\":1,\"title\":\"파전\"}"))
        .andExpect(status().isOk()).andExpect(header().string("Cache-Control","private, no-store"));
    for (var response : java.util.List.of(own, partner)) {
      assertThat(response.getContentAsString()).containsOnlyOnce("event:bucket").contains("data:changed");
    }
    assertThat(outside.getContentAsString()).doesNotContain("event:bucket");
    var first = service.list(2).items().get(0);
    String path = "/bucket/" + first.id();
    AuthContext.setUserId(2L);
    mvc.perform(delete(path+"?version=0")).andExpect(status().isForbidden());
    mvc.perform(put(path+"?version=0").contentType("application/json").content("{\"title\":\"edited\"}"))
        .andExpect(status().isForbidden());
    mvc.perform(put(path+"/completion?version=0").contentType("application/json").content("{\"done\":true}"))
        .andExpect(status().isOk());
    assertThat(service.list(1).items().get(0).completedOn()).isEqualTo("2026-12-22");
    mvc.perform(delete(path+"?version=0")).andExpect(status().isConflict());
    mvc.perform(put(path+"/completion?version=1").contentType("application/json")
        .content("{\"done\":true,\"day\":\"2026-12-23\"}")).andExpect(status().isBadRequest());
    service.complete(1,first.id(),1,true,LocalDate.parse("2026-10-01"));
    assertThat(service.list(2).items().get(0).completedOn()).isEqualTo("2026-10-01");
    service.complete(2,first.id(),2,false,null);
    assertThat(service.list(1).items().get(0).completedOn()).isNull();
    AuthContext.setUserId(3L);
    mvc.perform(get("/bucket")).andExpect(jsonPath("$.items").isEmpty());
    mvc.perform(delete(path+"?version=3")).andExpect(status().isNotFound());
    AuthContext.setUserId(5L);
    mvc.perform(get("/bucket")).andExpect(status().isForbidden());
    service.rename(1,first.id(),3,"일출");
    assertThat(service.list(2).items().get(0).title()).isEqualTo("일출");
    service.delete(1,first.id(),4);
    assertThat(service.list(2).items()).isEmpty();
    service.add(2,1,"산책");
    db.update("delete from married where id=1");
    assertThat(db.queryForObject("select count(*) from bucket_item",Integer.class)).isZero();
  }
}
