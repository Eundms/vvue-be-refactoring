package com.exciting.vvue.cycle;

import static com.exciting.vvue.cycle.CycleController.Automatic.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.exciting.vvue.auth.AuthContext;
import com.exciting.vvue.married.MarriedService;
import com.exciting.vvue.married.model.Married;
import com.exciting.vvue.user.model.User;
import com.exciting.vvue.user.model.Gender;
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
  final CycleStore store = new CycleStore(new JdbcTemplate(ds));
  final CycleController.Share only = new CycleController.Share(false,true,false,false);
  final CycleController.Period previous = new CycleController.Period(
      LocalDate.parse("2026-12-24"),LocalDate.parse("2026-12-28"));
  final CycleController.Period current = new CycleController.Period(LocalDate.parse("2027-01-23"),null);

  @BeforeEach void setup() throws Exception {
    var db = new JdbcTemplate(ds);
    db.execute("create table user(id bigint primary key)");
    db.execute("insert into user values (1),(2)");
    new CycleSchema(db,store,mapper).initialize();
    var a = mock(User.class);
    var b = mock(User.class);
    when(a.getGender()).thenReturn(Gender.FEMALE);
    when(b.getGender()).thenReturn(Gender.MALE);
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
    return new CycleController.Edit(1L,revision,List.of(records),28,5,3L,share,NEITHER);
  }

  CycleController.View fixture(long id,int day) throws Exception {
    return fixture(id, day, day);
  }

  CycleController.View fixture(long id, int day, int scenario) throws Exception {
    var response = api(id,day).get();
    assertEquals("no-store",response.getHeaders().getCacheControl());
    Path out = Files.createDirectories(Path.of("build/cycle"));
    mapper.writeValue(out.resolve(id+"-"+scenario+".json").toFile(),response.getBody());
    return response.getBody();
  }

  @Test void decemberEstimatesRemainVisibleAfterTheDayAndAfterAnotherEntry() throws Exception {
    var owner = api(1,22);
    var dec = Clock.fixed(Instant.parse("2026-12-22T00:00:00Z"), ZoneOffset.UTC);
    owner = new CycleController(store,couples,dec);
    var first = new CycleController.Period(LocalDate.parse("2026-12-07"),LocalDate.parse("2026-12-11"));
    var flags = new CycleController.Share(false,false,true,true);
    var result = owner.update(edit(0,flags,first)).getBody();
    assertEquals("2027-01-04", result.personal().periods().getFirst().start().toString());
    assertEquals("2027-01-08", result.personal().periods().getFirst().end().toString());
    assertEquals("2026-12-20", result.personal().ovulation().getFirst());
    assertEquals(new CycleController.Period(LocalDate.parse("2026-12-15"),LocalDate.parse("2026-12-20")),
        result.personal().fertile().getFirst());
    mapper.writeValue(Files.createDirectories(Path.of("build/cycle")).resolve("december.json").toFile(),result);
    AuthContext.setUserId(2L);
    var shared = owner.get().getBody().partner();
    assertNull(shared.actual());
    assertNull(shared.periods());
    assertEquals("2026-12-20",shared.ovulation().getFirst());
    var second = new CycleController.Period(LocalDate.parse("2027-01-04"),null);
    var later = api(1,20).update(edit(1,flags,first,second)).getBody();
    assertTrue(later.personal().ovulation().containsAll(List.of("2026-12-20","2027-01-17")));
    assertFalse(api(2,20).get().getBody().partner().ovulation().contains("2026-12-20"));
  }

  @Test void automaticLatestManualFallbackAndConsentHold() throws Exception {
    var edit = new CycleController.Edit(1,0,List.of(previous),28,5,3L,only,BOTH);
    api(1,20).update(edit);
    var auto = new CycleController.Edit(1,1,List.of(previous,current),28,5,3L,only,BOTH);
    var result = api(1,23).update(auto).getBody();
    assertEquals(30,result.history().interval());
    assertEquals(5,result.history().duration());
    assertEquals(1,result.history().completed());
    assertEquals("2027-02-22",result.personal().periods().getFirst().start().toString());
    assertTrue(result.personal().ovulation().contains("2027-02-07"));
    assertEquals("2027-02-18",api(2,25).get().getBody().partner().periods().get(1).start().toString());
    assertEquals("2027-02-22",api(2,26).get().getBody().partner().periods().getFirst().start().toString());
    assertEquals(28,api(1,26).get().getBody().mine().interval());
    var manual = api(1,26).update(edit(2,null,previous,current)).getBody();
    assertEquals("2027-02-20",manual.personal().periods().getFirst().start().toString());
  }

  @Test void changesAreIndependentAndResetUsesLatestHistory() throws Exception {
    var first = new CycleController.Period(LocalDate.parse("2026-11-24"),LocalDate.parse("2026-11-30"));
    var records = List.of(first,previous,current);
    var controller = api(1,24);
    var mode = new CycleController.Automatic(false,true);
    var a = controller.update(new CycleController.Edit(1,0,List.of(first,previous),32,5,3L,null,mode)).getBody();
    assertEquals(new CycleController.Period(LocalDate.parse("2027-01-25"),LocalDate.parse("2027-01-29")),
        a.personal().periods().getFirst());
    var b = controller.update(new CycleController.Edit(1,1,records,32,5,3L,null,mode)).getBody();
    assertEquals(mode,controller.get().getBody().mine().automatic());
    assertEquals(new CycleController.Period(LocalDate.parse("2027-02-24"),LocalDate.parse("2027-02-28")),
        b.personal().periods().getFirst());
    var durationOnly = new CycleController.Automatic(true,false);
    var c = controller.update(new CycleController.Edit(1,2,records,28,4,3L,null,durationOnly)).getBody();
    assertEquals(new CycleController.Period(LocalDate.parse("2027-02-22"),LocalDate.parse("2027-02-25")),
        c.personal().periods().getFirst());
    var reset = controller.update(new CycleController.Edit(1,3,records,28,5,3L,null,BOTH)).getBody();
    assertEquals("2027-02-26",reset.personal().periods().getFirst().end().toString());
    assertEquals(BOTH,controller.get().getBody().mine().automatic());
  }

  @Test void firstCompletedPeriod() {
    var first = new CycleController.Period(LocalDate.parse("2027-01-14"),LocalDate.parse("2027-01-20"));
    assertEquals(BOTH,api(1,21).get().getBody().mine().automatic());
    var controller=api(1,21);
    var view=controller.update(new CycleController.Edit(1,0,List.of(first),28,5,3L,null,BOTH)).getBody();
    assertEquals("2027-02-17",view.personal().periods().getFirst().end().toString());
  }

  @Test void lastSixForSpreadOnly() {
    var records = new java.util.ArrayList<CycleController.Period>();
    var start = LocalDate.of(2026,1,1);
    for (int days : new int[]{60,28,29,28,29,29,28}) {
      records.add(new CycleController.Period(start,start.plusDays(days==28 ? 3 : 4)));
      start = start.plusDays(days);
    }
    records.add(new CycleController.Period(start,null));
    assertEquals(new CycleHistory(6,6,28,4,28,29),CycleHistory.from(records));
  }

  @Test void variableCyclesAvoidExactOvulationAndEmptyHistoryUsesManualValues() throws Exception {
    var a=new CycleController.Period(LocalDate.parse("2026-11-20"),LocalDate.parse("2026-11-25"));
    var b=new CycleController.Period(LocalDate.parse("2026-12-15"),LocalDate.parse("2026-12-19"));
    var c=new CycleController.Period(LocalDate.parse("2027-01-18"),null);
    var settings=new CycleController.Edit(1,0,List.of(a,b,c),28,5,3L,null,BOTH);
    var result=api(1,22).update(settings).getBody();
    assertEquals(new CycleHistory(2,2,34,5,25,34),result.history());
    assertTrue(result.personal().ovulation().stream().noneMatch(d -> d.compareTo("2027-01-18")>=0));
    assertEquals("2027-02-21",result.personal().periods().getFirst().start().toString());
    assertEquals("2027-02-25",result.personal().periods().getFirst().end().toString());
    assertEquals("2027-02-12",result.personal().startRange().start().toString());
    assertEquals("2027-02-21",result.personal().startRange().end().toString());
    assertEquals("2027-01-27",result.personal().ovulationRange().start().toString());
    assertEquals("2027-02-11",result.personal().ovulationRange().end().toString());
    assertEquals("2027-01-22",result.personal().fertileRange().start().toString());
    fixture(1,22,31);
    var shared = new CycleController.Share(false,false,true,true);
    api(1,22).update(new CycleController.Edit(1,1,List.of(a,b,c),28,5,3L,shared,BOTH));
    var recipient = fixture(2,22,31).partner();
    assertNull(recipient.startRange());
    assertNull(recipient.periods());
    assertNull(recipient.actual());
    assertEquals(result.personal().ovulationRange(),recipient.ovulationRange());
    assertEquals(result.personal().fertileRange(),recipient.fertileRange());
    var manual = new CycleController.Plan(c.start(),31,4);
    assertEquals(manual,CycleHistory.from(List.of(c)).apply(manual,BOTH));
    assertFalse(new CycleController.Plan(c.start(),15,4).supportsEstimate());
  }

  @Test void delayedPublication() throws Exception {
    assertEquals(200,api(1,20).update(edit(0,only,previous)).getStatusCode().value());
    api(1,23).update(edit(1,only,previous,current));
    api(1,24).update(edit(2,only,previous,current));
    var mine = fixture(1,25);
    assertEquals("2027-02-20",mine.personal().periods().getFirst().start().toString());
    assertTrue(mine.personal().ovulation().contains("2027-02-05"));
    var peer = fixture(2,25).partner();
    assertFalse(mapper.writeValueAsString(peer).matches(".*(actual|ovulation|fertile|01-23|anchor|hold).*"));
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
    assertFalse(json.has("mine"));
    assertFalse(json.has("personal"));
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

  @Test void onlyFemaleOwnerCanManageRegardlessOfSlot() {
    var couple = couples.getMarriedByUserIdWithDetails(1L);
    var secondEdit = new CycleController.Edit(2L,0,List.of(current),28,5,3L,only,NEITHER);
    assertNull(api(2,25).get().getBody().mine());
    assertEquals(403,api(2,25).update(secondEdit).getStatusCode().value());
    when(couple.getSecond().getGender()).thenReturn(null);
    assertEquals(403,api(2,25).update(secondEdit).getStatusCode().value());
    when(couple.getSecond().getGender()).thenReturn(Gender.FEMALE);
    assertEquals(200,api(2,25).update(secondEdit).getStatusCode().value());
    assertNotNull(api(1,25).get().getBody().partner());
    when(couple.getSecond().getGender()).thenReturn(Gender.MALE);
    assertNull(api(1,25).get().getBody().partner());
    assertNull(api(2,25).get().getBody().personal());
    when(couples.getMarriedByUserIdWithDetails(1L)).thenReturn(null);
    assertEquals(403,api(1,25).update(edit(0,null,current)).getStatusCode().value());
  }

  @Test void legacyConsentDoesNotResume() {
    var plan = new CycleController.Plan(current.start(),28,5);
    store.save(1L,new CycleController.State(1,List.of(current),plan,3L,only,null,false,NEITHER));
    assertNull(api(2,25).get().getBody().partner());
    assertNull(api(1,25).get().getBody().mine().share());
    assertEquals(List.of(current),api(1,25).get().getBody().mine().records());
  }

  @Test void privateExample() throws Exception {
    fixture(1,20);
    var record = new CycleController.Period(LocalDate.parse("2027-01-08"),LocalDate.parse("2027-01-11"));
    api(1,20).update(edit(0,null,record));
    fixture(1,21);
    fixture(2,21);
    var flags = new CycleController.Share(false,true,true,true);
    api(1,21).update(edit(1,flags,record));
    var owner = fixture(1,21,22);
    var peer = fixture(2,21,22).partner();
    assertNull(peer.actual());
    assertEquals(owner.personal().fertile(),peer.fertile());
    assertEquals("2027-01-21",peer.ovulation().getFirst());
    assertEquals(new CycleController.Period(LocalDate.parse("2027-01-16"),owner.today()),
        peer.fertile().getFirst());
  }

  @Test void eachConsentMasksExactlyItsOwnField() throws Exception {
    String[] names = {"actual","periods","ovulation","fertile"};
    for (int mask=0; mask<16; mask++) {
      var flags = mask == 0 ? null : new CycleController.Share(
          (mask&1)!=0, (mask&2)!=0, (mask&4)!=0, (mask&8)!=0);
      var saved = api(1,21).update(edit(mask,flags,previous)).getBody();
      var owner = mapper.valueToTree(saved.personal());
      var peer = mapper.valueToTree(api(2,21).get().getBody());
      assertFalse(peer.has("mine") || peer.has("personal") || peer.has("history"));
      assertEquals(mask!=0,peer.has("partner"));
      assertEquals(Integer.bitCount(mask),peer.path("partner").size());
      for (int i=0;i<names.length;i++) {
        var field = names[i];
        if ((mask & (1<<i))!=0) assertEquals(owner.get(field),peer.path("partner").get(field));
        else assertFalse(peer.path("partner").has(field));
      }
    }
    assertEquals(400,api(1,21).update(edit(16,new CycleController.Share(false,false,false,false),
        previous)).getStatusCode().value());
    api(1,21).update(edit(16,null,previous));
    assertNull(api(2,21).get().getBody().partner());
  }

  @Test void newShareFlagDefaultsToPrivateForExistingRows() throws Exception {
    var db = new JdbcTemplate(ds);
    db.execute(Files.readString(Path.of("src/main/resources/db/migration/V26__private_cycle.sql")));
    db.update("INSERT INTO private_cycle VALUES (1,1,?)", """
        {"revision":1,"records":[{"start":"2026-12-24","end":"2026-12-28"}],
         "plan":{"anchor":"2026-12-24","interval":28,"duration":5},
         "link":3,"share":{"periods":true},"confirmed":true}
        """);
    new CycleSchema(db,store,mapper).initialize();
    assertFalse(api(1,21).get().getBody().mine().share().fertile());
    assertNull(api(2,21).get().getBody().partner().fertile());
    db.update("DELETE FROM user WHERE id=1");
    assertNull(api(2,21).get().getBody().partner());
  }

  @Test void sharedPredictionsMoveTogetherAcrossBoundary() {
    var flags = new CycleController.Share(false,true,true,true);
    api(1,20).update(edit(0,flags,previous));
    api(1,23).update(edit(1,flags,previous,current));
    var peer = api(2,25).get().getBody().partner();
    assertTrue(peer.ovulation().contains("2027-02-03"));
    assertTrue(peer.fertile().stream().anyMatch(p -> p.start().toString().equals("2027-01-29")));
    var after = api(2,26).get().getBody().partner();
    assertEquals("2027-02-05",after.ovulation().getFirst());
    assertEquals("2027-01-31",after.fertile().getFirst().start().toString());
  }

  @Test void firstRecordAndSettingsRoundTrip() throws Exception {
    var controller = api(1,20);
    var mvc = org.springframework.test.web.servlet.setup.MockMvcBuilders
        .standaloneSetup(controller).build();
    var first = new CycleController.Period(LocalDate.parse("2027-01-20"), null);
    var output = Files.createDirectories(Path.of("build/cycle"));
    for (int revision=0; revision<2; revision++) {
      var input = edit(revision,revision==0?null:only,first);
      var response = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
          .put("/cycle").contentType("application/json").content(mapper.writeValueAsBytes(input)))
          .andReturn().getResponse();
      assertEquals(200,response.getStatus());
      assertEquals(List.of(first),controller.get().getBody().mine().records());
      Files.write(output.resolve("saved-"+revision+".json"),response.getContentAsByteArray());
    }
    assertNotNull(api(2,20).get().getBody().partner().periods());
    assertNull(api(2,20).get().getBody().partner().actual());
  }

  @Test void consent() {
    assertEquals(401,apiWithoutLogin().get().getStatusCode().value());
    api(1,25).update(edit(0,null,current));
    assertNull(api(2,25).get().getBody().partner());
    assertEquals(409,api(1,25).update(edit(0,only,current)).getStatusCode().value());
    assertEquals(400,api(1,25).update(edit(1,only,current,current)).getStatusCode().value());
    api(1,25).update(edit(1,new CycleController.Share(false,false,true,false),current));
    var layer = api(2,25).get().getBody().partner();
    assertNull(layer.actual());
    assertNull(layer.periods());
    assertFalse(layer.ovulation().isEmpty());
    api(1,25).update(edit(2,new CycleController.Share(true,false,false,false),current));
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

  @Test void displayOnlyIsOwnerScopedAndVersioned() throws Exception {
    var owner = api(1,21);
    var fields = new CycleController.Display(true,false,true,true,false);
    var first = new CycleController.DisplayEdit(1,0,3L,fields);
    assertTrue(mapper.valueToTree(owner.get().getBody()).at("/mine/display").isNull());
    assertEquals(403,api(2,21).updateDisplay(first).getStatusCode().value());
    assertEquals(403,api(1,21).updateDisplay(new CycleController.DisplayEdit(2,0,3L,fields)).getStatusCode().value());
    assertEquals(409,owner.updateDisplay(new CycleController.DisplayEdit(1,0,4L,fields)).getStatusCode().value());
    assertEquals(400,owner.updateDisplay(new CycleController.DisplayEdit(1,0,3L,
        new CycleController.Display(true,false,false,false,false))).getStatusCode().value());
    var saved = owner.updateDisplay(first).getBody().mine();
    assertEquals(fields,saved.display());
    assertTrue(saved.records().isEmpty());
    assertNull(saved.share());
    assertEquals(BOTH,saved.automatic());
    assertEquals(409,owner.updateDisplay(first).getStatusCode().value());
    assertEquals(fields,api(1,22).get().getBody().mine().display());
    assertEquals(fields,owner.update(edit(1,only,previous)).getBody().mine().display());
    assertFalse(mapper.writeValueAsString(api(2,22).get().getBody()).contains("display"));
    AuthContext.clear();
    assertEquals(401,owner.updateDisplay(first).getStatusCode().value());
  }

  @Test void displayPreferencePreservesHoldAndSharedTimeline() {
    var flags = new CycleController.Display(true,true,false,false,true);
    var saved = api(1,21).update(new CycleController.Edit(1,0,List.of(previous),28,5,3L,only,NEITHER,flags));
    assertEquals(flags,saved.getBody().mine().display());
    api(1,23).update(edit(1,only,previous,current));
    var before = store.load(1);
    assertNotNull(before.hold());
    var peer = api(2,24).get().getBody().partner();
    var off = new CycleController.Display(false,true,false,false,true);
    var result = api(1,24).updateDisplay(new CycleController.DisplayEdit(1,2,3L,off)).getBody();
    assertEquals(off,result.mine().display());
    assertEquals(before.records(),result.mine().records());
    assertEquals(before.share(),result.mine().share());
    assertEquals(before.hold(),store.load(1).hold());
    assertEquals(peer,api(2,24).get().getBody().partner());
    assertEquals(409,api(1,24).updateDisplay(new CycleController.DisplayEdit(1,2,3L,flags)).getStatusCode().value());
    assertEquals(off,api(1,24).get().getBody().mine().display());
  }

  @Test void displayHttpRoundTrip() throws Exception {
    var controller = api(1,21);
    var mvc = org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(controller).build();
    var request = """
        {"owner":1,"revision":0,"link":3,
         "display":{"enabled":true,"actual":false,"periods":true,"fertile":false,"ovulation":true}}
        """;
    var response = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
        .put("/cycle/display").contentType("application/json").content(request)).andReturn().getResponse();
    assertEquals(200,response.getStatus());
    var expected = mapper.readTree(request).get("display");
    assertEquals(expected,mapper.readTree(response.getContentAsString()).at("/mine/display"));
    var next = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
        .get("/cycle")).andReturn().getResponse();
    assertEquals(expected,mapper.readTree(next.getContentAsString()).at("/mine/display"));
    assertEquals(409,mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
        .put("/cycle/display").contentType("application/json").content(request))
        .andReturn().getResponse().getStatus());
  }

  @Test void editingActualDatesRecalculatesOnlyFromTheLastGapAndCompletedDuration() {
    var first = new CycleController.Period(LocalDate.of(2026,11,26), LocalDate.of(2026,11,28));
    var started = new CycleController.Period(LocalDate.of(2027,1,22),null);
    var owner = api(1,31);
    var old = owner.update(new CycleController.Edit(1,0,List.of(first,previous,started),28,5,3L,null,BOTH)).getBody();
    assertEquals("2027-02-20",old.personal().periods().getFirst().start().toString());
    assertEquals(5,old.history().duration());
    var changed = new CycleController.Period(LocalDate.of(2027,1,24),LocalDate.of(2027,1,30));
    var next = owner.update(new CycleController.Edit(1,1,List.of(first,previous,changed),28,5,3L,null,BOTH)).getBody();
    assertEquals(31,next.history().interval());
    assertEquals(7,next.history().duration());
    assertEquals(new CycleController.Period(LocalDate.of(2027,2,24),LocalDate.of(2027,3,2)),
        next.personal().periods().getFirst());
    assertEquals(changed,owner.get().getBody().mine().records().getLast());
  }

  @Test void irregularRangeConsentAndHold() {
    var first = new CycleController.Period(LocalDate.of(2026,11,1),LocalDate.of(2026,11,5));
    var second = new CycleController.Period(LocalDate.of(2026,11,26),LocalDate.of(2026,11,30));
    var third = new CycleController.Period(LocalDate.of(2026,12,30),LocalDate.of(2027,1,3));
    var flags = new CycleController.Share(false,true,false,true);
    api(1,12).update(new CycleController.Edit(1,0,List.of(first,second,third),28,5,3L,flags,BOTH));
    var visible = api(2,31).get().getBody().partner();
    assertNotNull(visible.startRange());
    assertNotNull(visible.fertileRange());
    assertNull(visible.ovulationRange());
    assertNull(visible.actual());
    var fourth = new CycleController.Period(LocalDate.of(2027,1,31),null);
    var next = List.of(first,second,third,fourth);
    api(1,31).update(new CycleController.Edit(1,1,next,28,5,3L,flags,BOTH));
    assertEquals(visible,api(2,31).get().getBody().partner());
    assertNotEquals(visible.startRange(),api(1,31).get().getBody().personal().startRange());
    var ovulationOnly = new CycleController.Share(false,false,true,false);
    api(1,31).update(new CycleController.Edit(1,2,next,28,5,3L,ovulationOnly,BOTH));
    var peer = api(2,31).get().getBody().partner();
    assertNull(peer.startRange());
    assertNull(peer.fertileRange());
    assertNotNull(peer.ovulationRange());
  }
}
