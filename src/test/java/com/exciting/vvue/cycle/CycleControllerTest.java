package com.exciting.vvue.cycle;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.exciting.vvue.auth.AuthContext;
import com.exciting.vvue.married.MarriedService;
import com.exciting.vvue.married.model.Married;
import com.exciting.vvue.user.model.User;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.*;
import java.util.List;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

class CycleControllerTest {
  final ObjectMapper mapper = Jackson2ObjectMapperBuilder.json().featuresToDisable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).build();
  final MarriedService couples = mock(MarriedService.class);
  final SingleConnectionDataSource ds = new SingleConnectionDataSource(
      "jdbc:h2:mem:;MODE=MySQL;NON_KEYWORDS=USER",true);
  final CycleStore store = new CycleStore(new JdbcTemplate(ds),mapper);
  final CycleController.Share only = new CycleController.Share(false,true,false);
  final CycleController.Period previous = new CycleController.Period(
      LocalDate.parse("2026-12-24"),LocalDate.parse("2026-12-28"));
  final CycleController.Period current = new CycleController.Period(LocalDate.parse("2027-01-23"),null);

  @BeforeEach void setup() throws Exception {
    var db = new JdbcTemplate(ds);
    db.execute("create table user(id bigint primary key)");
    db.execute("insert into user values (1),(2)");
    db.execute(Files.readString(Path.of("src/main/resources/db/migration/V26__private_cycle.sql")));
    var a = mock(User.class);
    var b = mock(User.class);
    when(a.getId()).thenReturn(1L);
    when(b.getId()).thenReturn(2L);
    var pair = Married.builder().first(a).second(b).id(3L).build();
    when(couples.getMarriedByUserIdWithDetails(anyLong())).thenReturn(pair);
  }

  @AfterEach void close() {
    AuthContext.clear();
    ds.destroy();
  }

  CycleController api(long id,int day) {
    AuthContext.setUserId(id);
    return new CycleController(store,couples,Clock.fixed(
        Instant.parse("2027-01-"+day+"T14:59:59Z"),ZoneOffset.UTC));
  }

  CycleController.Edit edit(long revision,CycleController.Share share,CycleController.Period... records) {
    return new CycleController.Edit(1L,revision,List.of(records),28,5,3L,share);
  }

  CycleController.View fixture(long id,int day) throws Exception {
    var response = api(id,day).get();
    assertEquals("no-store",response.getHeaders().getCacheControl());
    Path out = Files.createDirectories(Path.of("build/cycle"));
    mapper.writeValue(out.resolve(id+"-"+day+".json").toFile(),response.getBody());
    return response.getBody();
  }

  @Test void delayedPublication() throws Exception {
    assertEquals(200,api(1,20).update(edit(0,only,previous)).getStatusCode().value());
    api(1,23).update(edit(1,only,previous,current));
    api(1,24).update(edit(2,only,previous,current));
    var mine = fixture(1,25);
    assertEquals("2027-02-20",mine.personal().periods().getFirst().start().toString());
    assertEquals("2027-02-06",mine.personal().ovulation().getFirst().toString());
    var peer = fixture(2,25).partner();
    assertFalse(mapper.writeValueAsString(peer).matches(".*(actual|ovulation|01-23|anchor|hold).*"));
    assertEquals("2027-01-21",peer.periods().getFirst().start().toString());
    assertEquals("2027-01-25",peer.periods().getFirst().end().toString());
    assertEquals("2027-02-18",peer.periods().get(1).start().toString());
    assertEquals("2027-02-22",peer.periods().get(1).end().toString());
    assertEquals(fixture(1,26).personal().periods(),fixture(2,26).partner().periods());
    assertEquals("2027-02-24",fixture(2,26).partner().periods().getFirst().end().toString());
  }

  @Test void midnightAndHttpPrivacy() throws Exception {
    api(1,20).update(edit(0,only,previous));
    api(1,23).update(edit(1,only,previous,current));
    var controller = new CycleController(store,couples,Clock.fixed(
        Instant.parse("2027-01-25T15:00:00Z"), ZoneOffset.UTC));
    AuthContext.setUserId(2L);
    var mvc = org.springframework.test.web.servlet.setup.MockMvcBuilders
        .standaloneSetup(controller).build();
    var response = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
        .get("/cycle?owner=1")).andReturn().getResponse();
    assertEquals(200,response.getStatus());
    var json = mapper.readTree(response.getContentAsString());
    assertEquals(2,json.at("/mine/owner").asInt());
    assertEquals(0,json.at("/mine/records").size());
    assertEquals(1,json.get("partner").size());
    assertEquals("2027-02-20",json.at("/partner/periods/0/start").asText());
    assertFalse(response.getContentAsString().contains("2027-01-23"));
    var forbidden = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
        .put("/cycle").contentType("application/json")
        .content(mapper.writeValueAsBytes(edit(0,only,current)))).andReturn().getResponse();
    assertEquals(403,forbidden.getStatus());
  }

  @Test void lateEntryAfterWindow() {
    api(1,20).update(edit(0,only,previous));
    api(1,26).update(edit(1,only,previous,current));
    var periods = api(2,26).get().getBody().partner().periods();
    assertEquals("2027-02-20",periods.getFirst().start().toString());
  }

  @Test void consent() {
    assertEquals(401,apiWithoutLogin().get().getStatusCode().value());
    api(1,25).update(edit(0,null,current));
    assertNull(api(2,25).get().getBody().partner());
    assertEquals(409,api(1,25).update(edit(0,only,current)).getStatusCode().value());
    assertEquals(400,api(1,25).update(edit(1,only,current,current)).getStatusCode().value());
    api(1,25).update(edit(1,new CycleController.Share(false,false,true),current));
    var layer = api(2,25).get().getBody().partner();
    assertNull(layer.actual());
    assertNull(layer.periods());
    assertFalse(layer.ovulation().isEmpty());
    api(1,25).update(edit(2,new CycleController.Share(true,false,false),current));
    assertEquals(List.of(current),api(2,25).get().getBody().partner().actual());
    api(1,25).update(edit(3,null,current));
    assertNull(api(2,25).get().getBody().partner());
    api(1,25).update(edit(4,only,current));
    var couple = couples.getMarriedByUserIdWithDetails(2L);
    when(couples.getMarriedByUserIdWithDetails(2L)).thenReturn(null);
    assertNull(api(2,25).get().getBody().partner());
    couple.setId(4L);
    when(couples.getMarriedByUserIdWithDetails(2L)).thenReturn(couple);
    assertNull(api(2,25).get().getBody().partner());
    assertNull(api(1,25).get().getBody().mine().share());
  }

  CycleController apiWithoutLogin() {
    var api = api(1,25);
    AuthContext.clear();
    return api;
  }
}
