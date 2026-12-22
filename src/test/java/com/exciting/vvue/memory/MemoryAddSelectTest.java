package com.exciting.vvue.memory;

import org.mockito.Mockito;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import com.exciting.vvue.picture.service.CloudFrontService;
import com.exciting.vvue.auth.model.OAuthUserInfo;
import com.exciting.vvue.auth.service.KeycloakVerifier;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.exciting.vvue.auth.dto.res.AuthResDto;
import com.exciting.vvue.memory.dto.req.MemoryAddReqDto;
import com.exciting.vvue.memory.model.DayMood;
import com.exciting.vvue.memory.dto.req.PlaceMemoryReqDto;
import com.exciting.vvue.memory.dto.res.MemoryResDto;
import com.exciting.vvue.memory.dto.res.PlaceCommentResDto;
import com.exciting.vvue.memory.dto.res.PlaceMemoryResDto;
import com.exciting.vvue.memory.dto.res.ScheduleResDto;
import com.exciting.vvue.memory.dto.res.UserMemoryResDto;
import com.exciting.vvue.place.dto.req.PlaceReqDto;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Testcontainers
@org.springframework.test.annotation.DirtiesContext(classMode = org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
public class MemoryAddSelectTest {

  @MockitoBean
  private KeycloakVerifier keycloak;
  @MockitoBean
  private CloudFrontService cloudFront;

  @Container
  public static final GenericContainer redisContainer =
      new GenericContainer(DockerImageName.parse("redis:latest"))
          .withExposedPorts(6379)
          .waitingFor(Wait.forListeningPort());
  @Container
  private static final MySQLContainer<?> mysqlContainer =
      new MySQLContainer<>("mysql:8.0.33")
          .withDatabaseName("testvvue")
          .withUsername("test")
          .withPassword("test")
          .waitingFor(Wait.forListeningPort());
  @Autowired
  private JdbcTemplate jdbcTemplate;
  @Autowired
  private MockMvc mockMvc;
  @Autowired
  private ObjectMapper objectMapper;
  private List<PlaceReqDto> places;
  private Map<Long, AuthResDto> authed;
  private List<ScheduleResDto> completed;

  @DynamicPropertySource
  static void configureProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.jpa.hibernate.ddl-auto", () -> "create");
    registry.add("spring.datasource.url", mysqlContainer::getJdbcUrl);
    registry.add("spring.datasource.username", mysqlContainer::getUsername);
    registry.add("spring.datasource.password", mysqlContainer::getPassword);

    registry.add("spring.redis.password", () -> "");
    registry.add("spring.redis.host", redisContainer::getHost);
    registry.add("spring.redis.port", () -> redisContainer.getMappedPort(6379));
  }

  // This container is reused across fresh JPA contexts. Release the JDBC-only
  // foreign key before Hibernate recreates the user table for the next case.
  @org.junit.jupiter.api.AfterEach
  void releaseCalendarTables() {
    jdbcTemplate.execute("DROP TABLE IF EXISTS testvvue.cycle_sharing");
    jdbcTemplate.execute("DROP TABLE IF EXISTS testvvue.cycle_record");
    jdbcTemplate.execute("DROP TABLE IF EXISTS testvvue.cycle_setting");
  }

  @BeforeEach
  void setup() throws Exception {
    setupDatabase();
    setupLogin();
    setupSchedule();
    setUpPlaces();
  }

  @Autowired
  private com.exciting.vvue.notification.repository.jpa.VvueNotificationJpaRepository notices;

  @Test
  void sharedVisitOnlyLocksWhenRequestedAndOpensForBothAfterReply() throws Exception {
    var writer = authed.get(1L).getAccessToken();
    var peer = authed.get(2L).getAccessToken();
    for (boolean locked : List.of(false, true)) {
      var date = locked ? "2025-11-10" : "2025-11-11";
      var schedule = createCalendarItem(writer, Map.of("scheduleName","산책","scheduleDate",date,
          "repeatCycle","NONREPEAT"));
      var body = Map.of("scheduleId",schedule,"scheduleName","산책","scheduleDate",date,
          "comment","첫 기록","placeMemories",List.of(Map.of("place",places.getFirst(),
              "rating",5,"comment","산책 기록","pictureIds",List.of())));
      var saved = mockMvc.perform(post(locked ? "/memory/letters" : "/memory")
          .header("Authorization",writer).contentType("application/json")
          .content(objectMapper.writeValueAsBytes(body))).andExpect(status().isOk()).andReturn();
      var id = objectMapper.readTree(saved.getResponse().getContentAsByteArray()).get("memoryId").asLong();
      var path = "/memory/" + id;
      mockMvc.perform(get(path).header("Authorization",writer)).andExpect(status().isOk())
          .andExpect(jsonPath("$.userMemories[0].comment").value("첫 기록"));
      var before = mockMvc.perform(get(path).header("Authorization",peer)).andExpect(status().isOk());
      if (locked) {
        before.andExpect(jsonPath("$.letterSender").isNotEmpty())
            .andExpect(jsonPath("$.userMemories").isEmpty()).andExpect(jsonPath("$.placeMemories").isEmpty());
        // The calendar also offers the ordinary editor to the second writer.
        var placeOnly = new HashMap<>(body);
        for (String blank : List.of("", "   ")) {
          placeOnly.put("comment", blank);
          mockMvc.perform(post("/memory").header("Authorization", peer).contentType("application/json")
              .content(objectMapper.writeValueAsBytes(placeOnly))).andExpect(status().isBadRequest());
        }
        mockMvc.perform(get(path).header("Authorization",peer)).andExpect(status().isOk())
            .andExpect(jsonPath("$.letterSender").isNotEmpty())
            .andExpect(jsonPath("$.userMemories").isEmpty()).andExpect(jsonPath("$.placeMemories").isEmpty());
        mockMvc.perform(post(path+"/reply").header("Authorization",peer).contentType("application/json")
            .content(objectMapper.writeValueAsBytes(Map.of("comment","답장")))).andExpect(status().isOk());
      } else {
        before.andExpect(jsonPath("$.letterSender").doesNotExist())
            .andExpect(jsonPath("$.userMemories[0].comment").value("첫 기록"))
            .andExpect(jsonPath("$.placeMemories.length()").value(1));
        mockMvc.perform(post("/memory").header("Authorization",peer).contentType("application/json")
            .content(objectMapper.writeValueAsBytes(Map.of("scheduleId",schedule,"scheduleName","산책",
                "scheduleDate",date,"comment","답장")))).andExpect(status().isOk())
            .andExpect(jsonPath("$.memoryId").value((int) id));
      }
      for (var token : List.of(writer,peer)) {
        mockMvc.perform(get(path).header("Authorization",token)).andExpect(status().isOk())
            .andExpect(jsonPath("$.letterSender").doesNotExist())
            .andExpect(jsonPath("$.userMemories[*].comment").value(
                org.hamcrest.Matchers.containsInAnyOrder("첫 기록","답장")))
            .andExpect(jsonPath("$.placeMemories.length()").value(1));
      }
    }
  }

  @Test
  void changingTheRulePreservesTheFirstVisitAndItsMemory() throws Exception {
    var token = authed.get(1L).getAccessToken();
    var initial = Map.of("scheduleName","성수 데이트","scheduleDate","2025-12-06",
        "repeatCycle","MONTHLY","plannedStops",List.of(Map.of("name","서점"),Map.of("name","공원")));
    var created = mockMvc.perform(post("/schedules").header("Authorization", token)
        .contentType("application/json").content(objectMapper.writeValueAsBytes(initial)))
        .andExpect(status().isOk()).andReturn();
    var id = objectMapper.readTree(created.getResponse().getContentAsByteArray()).get("scheduleId").asLong();
    var visit = jdbcTemplate.queryForObject("select id from schedule_occurrence where series_id=?",Long.class,id);
    var draft = Map.of("scheduleId",id,"scheduleName","성수 데이트","scheduleDate","2025-12-06",
        "occurrenceId",visit,"comment","함께 걸었다");
    mockMvc.perform(post("/memory").header("Authorization",token).contentType("application/json")
        .content(objectMapper.writeValueAsBytes(draft))).andExpect(status().is2xxSuccessful());
    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/schedules/"+id)
        .header("Authorization",token).contentType("application/json").content(objectMapper.writeValueAsBytes(
            Map.of("scheduleName","성수 데이트","scheduleDate","2026-01-08","repeatCycle","MONTHLY"))))
        .andExpect(status().isOk());
    mockMvc.perform(get("/schedules/"+id+"/visits/2025-12-06").header("Authorization",token))
        .andExpect(status().isOk()).andExpect(jsonPath("$.occurrenceId").value(visit))
        .andExpect(jsonPath("$.plannedPlaces[1]").value("공원"));
    mockMvc.perform(get("/schedules/"+id+"/visits/2026-02-08").header("Authorization",token))
        .andExpect(status().isOk()).andExpect(jsonPath("$.plannedStops").isEmpty());
    assertThat(jdbcTemplate.queryForObject("select count(*) from schedulememory where occurrence_id=?",Long.class,visit)).isOne();
  }

  @Test
  void deletingOneTimeScheduleDetachesItsVisit() throws Exception {
    var token = authed.get(1L).getAccessToken();
    var result = mockMvc.perform(post("/schedules").header("Authorization", token)
        .contentType("application/json").content("""
            {"scheduleName":"단건 일정","scheduleDate":"2026-12-06","repeatCycle":"NONREPEAT",
             "plannedStops":[{"name":"서울숲"}]}
            """)).andExpect(status().is2xxSuccessful()).andReturn();
    var id = objectMapper.readTree(result.getResponse().getContentAsByteArray()).get("scheduleId").asLong();
    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/schedules/" + id)
        .header("Authorization", token)).andExpect(status().is2xxSuccessful());
    assertThat(jdbcTemplate.queryForObject(
        "select count(*) from schedule_occurrence where source_schedule_id=? and series_id is null and status='CANCELLED'",
        Long.class, id)).isOne();
  }

  @Test
  void inboxPagesStayOrderedAndScopedToTheRecipient() throws Exception {
    addMemoryTest(1L, prepareReqMemory(1L, 0, 0));
    var notice = notices.findByReceiverId(2L).getLast();
    var page = org.springframework.data.domain.PageRequest.of(0, 1);
    var first = notices.findByReceiverIdAndIdLessThanOrderByIdDesc(2L, Long.MAX_VALUE, page);
    assertThat(first).extracting("id").containsExactly(notice.getId());
    assertThat(notices.findByReceiverIdAndIdLessThanOrderByIdDesc(2L, notice.getId(), page))
        .allMatch(entry -> entry.getId() < notice.getId());
    assertThat(notices.findByReceiverIdAndIdLessThanOrderByIdDesc(1L, Long.MAX_VALUE, page))
        .noneMatch(entry -> entry.getId().equals(notice.getId()));
  }

  @Test
  void newAuditTimesAreUtcAndLegacySeoulMidnightIsUnambiguous() throws Exception {
    addMemoryTest(1L, prepareReqMemory(1L, 0, 0));
    var notice = notices.findByReceiverId(2L).getLast();
    var utc = notice.getCreatedAtUtc();
    assertThat(utc).isBetween(java.time.Instant.now().minusSeconds(30), java.time.Instant.now().plusSeconds(1));
    assertThat(jdbcTemplate.queryForObject(
        "select abs(timestampdiff(second,created_at_utc,utc_timestamp())) from vvue_notification where id=?",
        Long.class, notice.getId())).isLessThan(30L);
    jdbcTemplate.update("update vvue_notification set created_at_utc=null, created_at='2026-12-05 00:00:00' where id=?", notice.getId());
    var old = notices.findById(notice.getId()).orElseThrow();
    assertThat(com.exciting.vvue.notification.dto.VvueNotificationResDto.from(old).getCreatedAt())
        .isEqualTo("2026-12-04T15:00:00Z");
  }

  @Test
  void replacingMyPhotosAndRemovingMyStopPreservesPartnersVisit() throws Exception {
    addMemoryTest(1L, prepareReqMemory(1L, 0, 0));
    addMemoryTest(2L, prepareReqMemory(2L, 0, 0));
    var original = getMemoryTest(1L, 1L);
    var shared = original.getPlaceMemories().getFirst();
    var mine = shared.getComments().stream().filter(n -> n.getUser().getId() == 1L).findFirst().orElseThrow();
    var partner = shared.getComments().stream().filter(n -> n.getUser().getId() == 2L).findFirst().orElseThrow();
    var changed = Map.of("entryId", mine.getId(), "place", places.get(0), "comment", "새 기록",
        "rating", 3.5, "pictureIds", List.of(3L));
    performEdit(Map.of("comment", "새 소감", "pictureId", 3L, "placeMemories", List.of(changed)))
        .andExpect(status().isOk());
    var updated = getMemoryTest(1L, 1L);
    var myStop = updated.getPlaceMemories().getFirst().getComments().stream()
        .filter(n -> n.getId().equals(mine.getId())).findFirst().orElseThrow();
    assertThat(myStop.getRating()).isEqualTo(3.5f);
    assertThat(myStop.getPictures()).extracting(p -> p.getId()).containsExactly(3L);
    var added = Map.of("place", Map.of("place_name", "호수 공원"), "comment", "함께 산책",
        "rating", 4, "pictureIds", List.of(3L));
    performEdit(Map.of("comment", "오후 산책", "placeMemories", List.of(added)))
        .andExpect(status().isOk());
    mockMvc.perform(get("/memory/1").header("Authorization", authed.get(2L).getAccessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.placeMemories.length()").value(2))
        .andExpect(jsonPath("$.placeMemories[1].place.placeName").value("호수 공원"))
        .andExpect(jsonPath("$.placeMemories[0].comments.length()").value(1))
        .andExpect(jsonPath("$.placeMemories[0].comments[0].id").value(partner.getId()))
        .andExpect(jsonPath("$.placeMemories[0].pictures.length()").value(3));
    assertThat(jdbcTemplate.queryForObject("select picture_id from usermemory where user_id=1", Long.class)).isNull();
    assertThat(jdbcTemplate.queryForObject("select picture_id from usermemory where user_id=2", Long.class)).isEqualTo(2L);
  }

  @Test
  void moodsBelongToEachAuthorAndOlderClientsPreserveThem() throws Exception {
    var own = prepareReqMemory(1L, 0, 0);
    own.setPictureId(null);
    own.setPlaceMemories(List.of());
    own.setComment("");
    own.setMood(DayMood.HURT);
    addMemoryTest(1L, own);
    var peer = prepareReqMemory(2L, 0, 0);
    peer.setMood(DayMood.CALM);
    addMemoryTest(2L, peer);

    performEdit(Map.of("comment", "", "placeMemories", List.of())).andExpect(status().isOk());
    var saved = readMoodDetail(2L);
    assertThat(saved.getUserMemories()).extracting(UserMemoryResDto::getMood)
        .containsExactlyInAnyOrder(DayMood.HURT, DayMood.CALM);
    performEdit(Map.of("comment", "함께 걸은 날", "placeMemories", List.of(), "mood", "NONE"))
        .andExpect(status().isOk());
    var updated = readMoodDetail(1L);
    assertThat(updated.getUserMemories()).extracting(UserMemoryResDto::getMood)
        .containsExactlyInAnyOrder(null, DayMood.CALM);
    assertThat(updated.getPlaceMemories().get(0).getComments().get(0).getRating()).isEqualTo(5f);
  }

  private MemoryResDto readMoodDetail(long viewer) throws Exception {
    var response = mockMvc.perform(get("/memory/1").header("Authorization", authed.get(viewer).getAccessToken()))
        .andExpect(status().isOk()).andReturn().getResponse();
    return objectMapper.readValue(response.getContentAsByteArray(), MemoryResDto.class);
  }

  private ResultActions performEdit(Map<String, Object> body) throws Exception {
    return mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/memory/1")
        .header("Authorization", authed.get(1L).getAccessToken()).contentType("application/json")
        .content(objectMapper.writeValueAsString(body)));
  }

  @Test
  void editOnlyOwnNotes() throws Exception {
    for (long author : List.of(1L, 2L)) {
      addMemoryTest(author, prepareReqMemory(author, 0, 0));
    }
    var detail = getMemoryTest(1L, 1L);
    var day = detail.getUserMemories().stream().filter(n -> n.getUser().getId().equals(1L)).findFirst().orElseThrow();
    var place = detail.getPlaceMemories().get(0).getComments().stream()
        .filter(n -> n.getUser().getId().equals(1L)).findFirst().orElseThrow();
    for (String path : List.of("day/" + day.getId(), "place/" + place.getId())) {
      for (long author : List.of(1L, 2L)) {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .put("/memory/1/notes/" + path)
                .header("Authorization", authed.get(author).getAccessToken())
                .contentType("application/json").content("{\"comment\":\"edited-" + author + "\"}"))
            .andExpect(author == 1 ? status().isOk() : status().is4xxClientError());
      }
    }
    var updated = getMemoryTest(1L, 2L);
    assertThat(updated.getUserMemories()).filteredOn(n -> n.getId().equals(day.getId()))
        .extracting(UserMemoryResDto::getComment).containsExactly("edited-1");
    assertThat(updated.getPlaceMemories().get(0).getComments()).filteredOn(n -> n.getId().equals(place.getId()))
        .extracting(PlaceCommentResDto::getComment).containsExactly("edited-1");
  }

  @Test
  void 추억작성_테스트() throws Exception {

    MemoryAddReqDto reqDto = prepareReqMemory(1L, 0, 0);

    // Named stops can be recorded before their exact map locations are known.
    String[] names = {"서울숲", "성수동 골목 식당"};
    for (String name : names) {
      PlaceReqDto place = PlaceReqDto.builder().place_name(name).build();
      reqDto.getPlaceMemories().add(new PlaceMemoryReqDto(place, 5.0f, name, List.of(1L)));
    }
    addMemoryTest(1L, reqDto);

    MemoryResDto resDto = getMemoryTest(1L, 1L);
    for (MemoryResDto view : List.of(resDto, getMemoryTest(1L, 2L))) {
      assertThat(view.getPlaceMemories()).extracting(row -> row.getPlace().getPlaceName())
          .containsExactly(places.get(0).getPlace_name(), names[0], names[1]);
    }
    assertAll(
        () -> {
          assertThat(resDto.getScheduleInfo().getName()).isEqualTo(reqDto.getScheduleName());
          assertThat(resDto.getScheduleInfo().getDate()).isEqualTo(reqDto.getScheduleDate());
        }
    );


  }

  @Test
  void albumOrdersByVisitDateThenNewestIdAcrossPages() throws Exception {
    addMemoryTest(1L,prepareReqMemory(1L,0,1));
    addMemoryTest(1L,prepareReqMemory(2L,0,0));
    addMemoryTest(1L,prepareReqMemory(3L,0,5));
    String token = authed.get(1L).getAccessToken();
    mockMvc.perform(get("/memory").param("size","2").header("Authorization",token))
        .andExpect(status().isOk()).andExpect(jsonPath("$.allMemories[0].scheduleMemoryId").value(2))
        .andExpect(jsonPath("$.allMemories[1].scheduleMemoryId").value(3))
        .andExpect(jsonPath("$.lastCursorId").value(3)).andExpect(jsonPath("$.hasNext").value(true));
    var next = get("/memory").param("size","2").param("nextCursor","3").header("Authorization",token);
    mockMvc.perform(next).andExpect(status().isOk()).andExpect(jsonPath("$.allMemories[0].scheduleMemoryId").value(1))
        .andExpect(jsonPath("$.hasNext").value(false));
    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/memory/3").header("Authorization",token))
        .andExpect(status().isOk());
    mockMvc.perform(next.param("cursorDate","1990-12-08")).andExpect(status().isOk())
        .andExpect(jsonPath("$.allMemories[0].scheduleMemoryId").value(1));
  }

  @Test
  void editingAMemoryMovesItsPreviouslyLinkedVisitOnTheMap() throws Exception {
    var req = prepareReqMemory(1L, 0, 0);
    var row = req.getPlaceMemories().getFirst();
    row.setPlace(PlaceReqDto.builder().place_name("동네 카페").build());
    row.setComment("첫 방문");
    row.setPictureIds(List.of(1L));
    addMemoryTest(1L, req);
    var source = getMemoryTest(1L,1L).getPlaceMemories().getFirst();
    jdbcTemplate.update("insert into visit_place_link(memory_id,source_id,kakao_id,name,longitude,latitude) values(1,?,51,'기존 지점',127,37)",source.getPlace().getId());
    var map = get("/memory-place").header("Authorization", authed.get(1L).getAccessToken());
    mockMvc.perform(map).andExpect(status().isOk()).andExpect(jsonPath("$.placeMemories[0].place.placeName").value("기존 지점"));
    var edited = Map.of("entryId",source.getComments().getFirst().getId(),"place",places.getFirst(),
        "rating",5,"pictureIds",List.of(1L),"comment","첫 방문");
    performEdit(Map.of("placeMemories",List.of(edited),"comment","산책")).andExpect(status().isOk());
    mockMvc.perform(map).andExpect(status().isOk())
        .andExpect(jsonPath("$.placeMemories.length()").value(1))
        .andExpect(jsonPath("$.placeMemories[0].place.placeName").value(places.getFirst().getPlace_name()))
        .andExpect(jsonPath("$.placeMemories[0].memoryAtPlaceDtos[0].placePictures.length()").value(1))
        .andExpect(jsonPath("$.placeMemories[0].memoryAtPlaceDtos[0].reviews[0].comment").value("첫 방문"));
  }

  @Test
  void 두사람이_재방문한_장소의_사진과_후기는_방문일별로_묶인다() throws Exception {
    // Insert the newer visit first to distinguish calendar order from insertion order.
    for (int visit = 0; visit < 2; visit++) {
      for (long author : List.of(1L, 2L)) {
        long photo = 2L * visit + author;
        MemoryAddReqDto memory = prepareReqMemory(photo, 0, visit);
        PlaceMemoryReqDto entry = memory.getPlaceMemories().get(0);
        entry.setComment("visit-" + visit + "-author-" + author);
        entry.setPictureIds(List.of(photo));
        addMemoryTest(author, memory);
      }
    }
    for (long viewer : List.of(1L, 2L)) {
      var response = mockMvc.perform(get("/memory-place")
              .header("Authorization", authed.get(viewer).getAccessToken()))
          .andExpect(status().isOk()).andReturn().getResponse();
      var map = objectMapper.readTree(response.getContentAsByteArray());
      assertThat(map.get("placeMemories").size()).isOne();
      var visits = map.at("/placeMemories/0/memoryAtPlaceDtos");
      assertThat(visits.size()).isEqualTo(2);
      for (int i = 0; i < 2; i++) {
        var visit = visits.get(i);
        assertThat(visit.get("scheduleDate").asText()).isEqualTo(completed.get(i).getDate().toString());
        assertThat(visit.get("placePictures").size()).isEqualTo(2);
        assertThat(visit.get("reviews").size()).isEqualTo(2);
        for (int j = 0; j < 2; j++) {
          assertThat(visit.get("reviews").get(j).get("comment").asText())
              .isEqualTo("visit-" + i + "-author-" + (j + 1));
        }
        getMemoryTest(visit.get("memoryId").asLong(), viewer);
      }
    }

    jdbcTemplate.update("insert into user (id,nickname,provider,provider_id) values (3,'c','test-realm','c'),(4,'d','test-realm','d')");
    jdbcTemplate.update("insert into married (first_id,second_id) values (3,4)");
    var otherViewer = sendLoginRequest(3L).getAccessToken();
    mockMvc.perform(get("/memory-place").header("Authorization", otherViewer))
        .andExpect(status().isOk()).andExpect(jsonPath("$.placeMemories").isEmpty());
    var schedule = completed.getFirst();
    var visit = "/schedules/" + schedule.getId() + "/visits/" + schedule.getDate();
    mockMvc.perform(get("/schedules/" + schedule.getId()).header("Authorization", otherViewer))
        .andExpect(status().isNotFound());
    mockMvc.perform(get(visit).header("Authorization", otherViewer)).andExpect(status().isNotFound());
    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(visit)
        .header("Authorization", otherViewer).contentType("application/json").content("{\"plannedStops\":[]}"))
        .andExpect(status().isNotFound());
    var retained = getMemoryTest(1L, 1L);
    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/memory/1")
        .header("Authorization", otherViewer)).andExpect(status().is4xxClientError());
    assertThat(getMemoryTest(1L, 1L)).usingRecursiveComparison().isEqualTo(retained);

  }

  @Autowired private com.exciting.vvue.picture.service.PhotoObjectCleanup photoCleanup;
  @MockitoBean private software.amazon.awssdk.services.s3.S3Client objectStore;

  @Test
  void anotherCouplesPhotoCannotBeAttached() throws Exception {
    jdbcTemplate.update("update picture set url='image/married/2/foreign' where id=6");
    var request = prepareReqMemory(1L, 0, 0);
    request.getPlaceMemories().getFirst().setPictureIds(List.of(6L));
    mockMvc.perform(post("/memory").header("Authorization", authed.get(1L).getAccessToken())
        .contentType("application/json").content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isNotFound());
    assertThat(jdbcTemplate.queryForObject("select count(*) from usermemory", Long.class)).isZero();
  }

  @Test
  void cleanupProtectsUsedPhotosAndCommitsTombstoneBeforeDeletingBytes() {
    String used = jdbcTemplate.queryForObject("select url from picture where id=1", String.class);
    String unused = jdbcTemplate.queryForObject("select url from picture where id=6", String.class);
    photoCleanup.reserve(used, used);
    photoCleanup.reserve(unused, unused);
    jdbcTemplate.update("update photo_object_lease set check_after=0");
    photoCleanup.collect(used);
    photoCleanup.collect(unused);
    Mockito.verifyNoInteractions(objectStore);
    assertThat(jdbcTemplate.queryForObject("select is_deleted from picture where id=1", Boolean.class)).isFalse();
    assertThat(jdbcTemplate.queryForObject("select is_deleted from picture where id=6", Boolean.class)).isTrue();
    photoCleanup.collect(unused);
    assertThat(jdbcTemplate.queryForObject("select count(*) from photo_object_lease where object_key=?", Long.class, unused)).isZero();
    Mockito.verify(objectStore).deleteObject(Mockito.<java.util.function.Consumer<
        software.amazon.awssdk.services.s3.model.DeleteObjectRequest.Builder>>any());
  }

  @Test
  void deletingVisitPreservesSharedPhotosAndReviews() throws Exception {
    var deleted = prepareReqMemory(5L, 0, 0);
    deleted.getPlaceMemories().get(0).setPictureIds(List.of(5L, 6L));
    addMemoryTest(1L, deleted);
    var retained = prepareReqMemory(4L, 0, 1);
    retained.getPlaceMemories().get(0).setPictureIds(List.of(5L));
    addMemoryTest(2L, retained);
    var before = getMemoryTest(2L, 2L);
    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/memory/1")
            .header("Authorization", authed.get(1L).getAccessToken()))
        .andExpect(status().isOk());
    for (long viewer : List.of(1L, 2L)) {
      assertThat(getMemoryTest(2L, viewer)).usingRecursiveComparison().isEqualTo(before);
    }
    assertThat(jdbcTemplate.queryForObject("select is_deleted from picture where id=6", Boolean.class)).isTrue();
    assertThat(jdbcTemplate.queryForObject("select is_deleted from picture where id=5", Boolean.class)).isFalse();
  }

  @Test
  void endingRecurringSchedulePreservesPastVisitsAndOtherSchedulesPhotos() throws Exception {
    var first = prepareReqMemory(5L, 0, 4);
    first.getPlaceMemories().get(0).setPictureIds(List.of(5L));
    addMemoryTest(1L, first);
    var next = prepareReqMemory(6L, 0, 4);
    next.setScheduleDate("2024-09-08");
    addMemoryTest(2L, next);
    var retained = prepareReqMemory(4L, 0, 3);
    retained.getPlaceMemories().get(0).setPictureIds(List.of(5L));
    addMemoryTest(1L, retained);
    var before = getMemoryTest(3L, 1L);

    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/schedules/5")
            .header("Authorization", authed.get(1L).getAccessToken()))
        .andExpect(status().isOk());

    assertThat(jdbcTemplate.queryForObject("select count(*) from schedulememory where schedule_id=5", Integer.class)).isEqualTo(2);
    assertThat(getMemoryTest(3L, 1L)).usingRecursiveComparison().isEqualTo(before);
    assertThat(jdbcTemplate.queryForObject("select is_deleted from picture where id=5", Boolean.class)).isFalse();
    assertThat(jdbcTemplate.queryForObject("select is_deleted from picture where id=6", Boolean.class)).isFalse();
  }

  @Test
  void deletedOriginalAppearsAsItsOwnCalendarVisit() throws Exception {
    var entry = prepareReqMemory(5L, 0, 3);
    addMemoryTest(1L, entry);
    long occurrenceId = jdbcTemplate.queryForObject("select occurrence_id from schedulememory where id=1", Long.class);
    jdbcTemplate.update("delete from schedule where id=4");
    assertThat(jdbcTemplate.queryForObject("select source_schedule_id from schedule_occurrence where id=?", Long.class, occurrenceId)).isEqualTo(4L);
    assertThat(jdbcTemplate.queryForObject("select series_id from schedule_occurrence where id=?", Long.class, occurrenceId)).isNull();
    mockMvc.perform(get("/schedules/calendar-daily").param("date", "2024-01-01")
            .header("Authorization", authed.get(1L).getAccessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.archivedVisits[0].memoryId").value(1))
        .andExpect(jsonPath("$.archivedVisits[0].scheduleName").value("신년여행"));
  }

  MemoryAddReqDto prepareReqMemory(Long pictureId, int placeIdx, int scheduleIdx) {
    List<PlaceMemoryReqDto> placeMemories1 = new ArrayList<>();
    placeMemories1.add(new PlaceMemoryReqDto(
        places.get(placeIdx),
        5.0f,
        "유저1_장소_커멘트",
        List.of(1L, 2L, 3L)
    ));

    ScheduleResDto schedule = completed.get(scheduleIdx);
    return new MemoryAddReqDto(schedule.getId(), schedule.getName(), schedule.getDate(), "커멘트1",
        pictureId, placeMemories1);
  }

  void addMemoryTest(Long userId, MemoryAddReqDto user1Req) throws Exception {
    AuthResDto user1 = authed.get(userId);

    ResultActions resultActions = mockMvc.perform(post("/memory")
        .contentType("application/json")
        .header("Authorization", user1.getAccessToken())
        .content(objectMapper.writeValueAsString(user1Req))
    );
    resultActions.andExpect(status().isOk());
  }


  MemoryResDto getMemoryTest(Long memoryId, Long userId) throws Exception {
    AuthResDto user1 = authed.get(userId);

    ResultActions resultActions = mockMvc.perform(get("/memory/" + memoryId)
        .header("Authorization", user1.getAccessToken())
    );

    // 응답을 DTO로 변환
    String jsonResponse = resultActions.andReturn().getResponse().getContentAsString();
    MemoryResDto memoryResDto = objectMapper.readValue(jsonResponse, MemoryResDto.class);

    // DTO 필드 값 검증
    assertThat(memoryResDto).isNotNull();
    assertThat(memoryId).isEqualTo(memoryResDto.getId()); // MemoryResDto의 id 검증

    // ScheduleInfo 검증
    assertThat(memoryResDto.getScheduleInfo()).isNotNull();
    assertThat(memoryResDto.getScheduleInfo().getId()).isNotNull();
    assertThat(memoryResDto.getScheduleInfo().getName()).isNotNull();
    assertThat(memoryResDto.getScheduleInfo().getDate()).isNotNull();

    // userMemories 검증
    assertThat(memoryResDto.getUserMemories()).isNotNull();
    assertThat(memoryResDto.getUserMemories().isEmpty()).isFalse();

    UserMemoryResDto userMemoryResDto = memoryResDto.getUserMemories().get(0);
    assertThat(userMemoryResDto.getId()).isNotNull();
    assertThat(userMemoryResDto.getComment()).isNotNull();
    assertThat(userMemoryResDto.getPicture()).isNotNull();
    assertThat(userMemoryResDto.getUser()).isNotNull();
    assertThat(userMemoryResDto.getUser().getId()).isNotNull();
    assertThat(userMemoryResDto.getUser().getNickname()).isNotNull();
    assertThat(userMemoryResDto.getUser().getPicture()).isNotNull();

    // placeMemories 검증
    assertThat(memoryResDto.getPlaceMemories()).isNotNull();
    assertThat(memoryResDto.getPlaceMemories().isEmpty()).isFalse();

    PlaceMemoryResDto placeMemoryResDto = memoryResDto.getPlaceMemories().get(0);
    assertThat(placeMemoryResDto.getPlace()).isNotNull();
    assertThat(placeMemoryResDto.getPictures()).isNotNull();
    assertThat(placeMemoryResDto.getPictures().isEmpty()).isFalse();
    assertThat(placeMemoryResDto.getComments()).isNotNull();

    PlaceCommentResDto placeCommentResDto = placeMemoryResDto.getComments().get(0);
    assertThat(placeCommentResDto.getId()).isNotNull();
    assertThat(placeCommentResDto.getRating()).isNotNull();
    assertThat(placeCommentResDto.getComment()).isNotNull();
    assertThat(placeCommentResDto.getUser()).isNotNull();
    assertThat(placeCommentResDto.getUser().getId()).isNotNull();
    assertThat(placeCommentResDto.getUser().getNickname()).isNotNull();
    assertThat(placeCommentResDto.getUser().getPicture()).isNotNull();
    return memoryResDto;
  }

  void setupDatabase() throws IOException {
    String[] sqlFilePath = new String[]{"src/test/resources/sql/0_picture.sql",
        "src/test/resources/sql/1_regist_data.sql",
        "src/test/resources/sql/2_marry.sql",
        "src/test/resources/sql/3_update_married.sql",
        "src/test/resources/sql/4_add_default_schedule.sql"
    };

    for (String sqlFile : sqlFilePath) {
      String sql = Files.lines(Paths.get(sqlFile))
          .collect(Collectors.joining("\n"));

      for (String query : sql.split(";")) {
        if (!query.trim().isEmpty()) {
          jdbcTemplate.execute(query.trim());
        }
      }
    }

  }

  void setupLogin() throws Exception {
    authed = new HashMap<>();
    authed.put(1L, sendLoginRequest(1L));
    authed.put(2L, sendLoginRequest(2L));
  }

  private AuthResDto sendLoginRequest(Long id) throws Exception {
    var identity = Mockito.mock(OAuthUserInfo.class);
    String subject = Map.of(1L, "a", 2L, "b", 3L, "c").get(id);
    Mockito.when(identity.getProvider()).thenReturn("test-realm");
    Mockito.when(identity.getProviderId()).thenReturn(subject);
    String authorization = "Bearer fixture-" + subject;
    Mockito.when(keycloak.verify(authorization)).thenReturn(identity);
    ResultActions resultActions = mockMvc.perform(post("/auth").header("Authorization", authorization));

    resultActions.andExpect(status().isOk())
        .andExpect(jsonPath("$.userId").exists())
        .andExpect(jsonPath("$.refreshToken").doesNotExist())
        .andExpect(jsonPath("$.accessToken").exists())
        .andExpect(jsonPath("$.stage").exists());

    MvcResult mvcResult = resultActions.andReturn();
    String responseBody = mvcResult.getResponse().getContentAsString();
    return objectMapper.readValue(responseBody, AuthResDto.class);
  }

  private void setupSchedule() throws IOException {

    completed = List.of(
        new ScheduleResDto(1L, "결혼기념일", LocalDate.parse("2025-01-08")),
        new ScheduleResDto(2L, "남편생일", LocalDate.parse("1990-12-08")),
        new ScheduleResDto(3L, "아내생일", LocalDate.parse("1995-08-13")),
        new ScheduleResDto(4L, "신년여행", LocalDate.parse("2024-01-01")),
        new ScheduleResDto(5L, "매달 저녁 약속", LocalDate.parse("2024-08-08")),
        new ScheduleResDto(6L, "남편생일", LocalDate.parse("1990-12-08"))
    );
  }

  private void setUpPlaces() throws Exception {
    places = objectMapper.readValue(
        new File("src/test/resources/places.json"), // JSON 파일 경로
        objectMapper.getTypeFactory().constructCollectionType(List.class, PlaceReqDto.class)
    );
  }

  @Test
  void calendarMigrationPreservesLinkedVisitsAndLegacyWrites() throws Exception {
    String owner = authed.get(1L).getAccessToken();
    String peer = authed.get(2L).getAccessToken();
    var legacy = Map.of("scheduleName","영화", "scheduleDate","2024-02-17",
        "repeatCycle","MONTHLY","plannedStops",List.of(Map.of("name","극장")));
    long id = createCalendarItem(owner, legacy);
    mockMvc.perform(post("/memory").header("Authorization",owner).contentType("application/json")
        .content(objectMapper.writeValueAsBytes(Map.of("scheduleId",id,"scheduleName","영화",
            "scheduleDate","2024-02-17","comment","함께 본 영화")))).andExpect(status().isOk());
    // Reconstruct the pre-V23 shape only inside this disposable MySQL container.
    jdbcTemplate.execute("ALTER TABLE schedule DROP COLUMN personal_owner_id, DROP COLUMN start_time, DROP COLUMN end_time");
    var before = jdbcTemplate.queryForList("select * from schedule order by id");
    var links = "select s.id,r.rule_position,o.id as visit,v.name,m.id as memory from schedule s "
        + "join schedule_rule r on r.schedule_id=s.id join schedule_occurrence o on o.series_id=s.id "
        + "join visit_stop v on v.occurrence_id=o.id join schedulememory m on m.occurrence_id=o.id";
    var linked = jdbcTemplate.queryForList(links);
    assertThat(linked).isNotEmpty();
    jdbcTemplate.execute(Files.readString(Paths.get("src/main/resources/db/migration/V23__calendar_owner_time.sql")));
    var after = jdbcTemplate.queryForList("select * from schedule order by id");
    for (var row : after) {
      for (var column : List.of("personal_owner_id", "start_time", "end_time")) {
        assertThat(row).containsKey(column);
        assertThat(row.remove(column)).isNull();
      }
    }
    assertThat(after).isEqualTo(before);
    assertThat(jdbcTemplate.queryForList(links)).isEqualTo(linked);
    mockMvc.perform(get("/schedules/"+id).header("Authorization",peer))
        .andExpect(status().isOk()).andExpect(jsonPath("$.plannedPlaces[0]").value("극장"));
    createCalendarItem(peer, legacy);
    createCalendarItem(owner, Map.of("scheduleName", "저녁 운동", "scheduleDate", "2026-12-21",
        "repeatCycle", "NONREPEAT", "personal", true, "allDay", false,
        "startTime", "19:00", "endTime", "20:00"));
    var calendar = jdbcTemplate.queryForList("select * from schedule order by id");
    var notifications = jdbcTemplate.queryForList("select id,notification_type from vvue_notification order by id");
    assertThat(notifications).isNotEmpty();

    // Rebuild the V23-only state in the disposable test database before applying V24 and V25.
    for (String table : List.of("taste_answer_item", "taste_answer", "taste_round",
        "taste_option", "taste_question_version")) jdbcTemplate.execute("drop table " + table);
    jdbcTemplate.execute("alter table notification_preferences drop column taste_push");
    jdbcTemplate.update("insert into notification_preferences(user_id,reminder_mask,letter_push) "
        + "values(1,130,false) on duplicate key update reminder_mask=130,letter_push=false");
    new org.springframework.jdbc.datasource.init.ResourceDatabasePopulator(
        new org.springframework.core.io.ClassPathResource("db/migration/V24__taste_push.sql"),
        new org.springframework.core.io.ClassPathResource("db/migration/V25__taste_notes.sql"))
        .execute(jdbcTemplate.getDataSource());
    catalog.run(null);
    assertThat(jdbcTemplate.queryForObject("select count(*) from taste_question_version", Integer.class)).isEqualTo(100);
    assertThat(jdbcTemplate.queryForList("select * from schedule order by id")).isEqualTo(calendar);
    assertThat(jdbcTemplate.queryForList(links)).isEqualTo(linked);
    assertThat(jdbcTemplate.queryForList("select id,notification_type from vvue_notification order by id"))
        .isEqualTo(notifications);
    assertThat(jdbcTemplate.queryForObject("select count(*) from notification_preferences "
        + "where user_id=1 and reminder_mask=130 and letter_push=false and taste_push is null",
        Integer.class)).isOne();
  }

  @Autowired
  @org.springframework.beans.factory.annotation.Qualifier("tasteCatalog")
  private org.springframework.boot.ApplicationRunner catalog;

  private long createCalendarItem(String token, Object body) throws Exception {
    var response = mockMvc.perform(post("/schedules").header("Authorization",token)
        .contentType("application/json").content(objectMapper.writeValueAsBytes(body)))
        .andExpect(status().isOk()).andReturn().getResponse();
    return objectMapper.readTree(response.getContentAsByteArray()).get("scheduleId").asLong();
  }

  @Test
  void personalCalendarPermissionsAndTimes() throws Exception {
    var owner = authed.get(1L).getAccessToken();
    var peer = authed.get(2L).getAccessToken();
    String date = "2024-02-17";
    var legacy = Map.of("scheduleName","약속","scheduleDate",date,"repeatCycle","MONTHLY");
    var body = new HashMap<String,Object>(legacy);
    body.put("personal",true);
    body.put("allDay",false);
    body.put("startTime","00:00");
    body.put("endTime","01:00");
    long notifications = notices.count();
    long id = createCalendarItem(owner,body);
    String url = "/schedules/"+id;
    mockMvc.perform(get(url).header("Authorization",peer)).andExpect(status().isOk())
        .andExpect(jsonPath("$.personalOwnerId").value(1)).andExpect(jsonPath("$.startTime").value("00:00"));
    mockMvc.perform(put(url).header("Authorization",peer).contentType("application/json")
        .content(objectMapper.writeValueAsBytes(legacy))).andExpect(status().isForbidden());
    mockMvc.perform(delete(url).header("Authorization",peer)).andExpect(status().isForbidden());
    mockMvc.perform(put(url+"/visits/"+date).header("Authorization",peer).contentType("application/json")
        .content("{\"plannedStops\":[]}")).andExpect(status().isForbidden());
    mockMvc.perform(post("/memory").header("Authorization",owner).contentType("application/json")
        .content(objectMapper.writeValueAsBytes(Map.of("scheduleId",id,"scheduleDate",date,
            "scheduleName","약속","comment","개인")))).andExpect(status().isForbidden());
    mockMvc.perform(put(url).header("Authorization",owner).contentType("application/json")
        .content(objectMapper.writeValueAsBytes(legacy))).andExpect(status().isOk());
    mockMvc.perform(get(url+"/visits/2024-03-17").header("Authorization",peer))
        .andExpect(status().isOk()).andExpect(jsonPath("$.endTime").value("01:00"));
    assertThat(notices.count()).isEqualTo(notifications);
    long shared = createCalendarItem(peer,legacy);
    mockMvc.perform(get("/schedules/calendar-daily?date="+date).header("Authorization",peer))
        .andExpect(status().isOk()).andExpect(jsonPath("$.schedules[0].scheduleResDto.id").value(shared));
    mockMvc.perform(get("/schedules/calendar?year=2024&month=2").header("Authorization",peer))
        .andExpect(status().isOk()).andExpect(jsonPath("$.ownerSlots['2024-02-17'].length()").value(2));
    body.put("startTime","02:00");
    mockMvc.perform(put(url).header("Authorization",owner).contentType("application/json")
        .content(objectMapper.writeValueAsBytes(body))).andExpect(status().isBadRequest());
    body.remove("endTime");
    mockMvc.perform(put(url).header("Authorization",owner).contentType("application/json")
        .content(objectMapper.writeValueAsBytes(body))).andExpect(status().isOk());
    body.put("allDay",true);
    mockMvc.perform(put(url).header("Authorization",owner).contentType("application/json")
        .content(objectMapper.writeValueAsBytes(body))).andExpect(status().isOk());
    mockMvc.perform(get(url).header("Authorization",peer)).andExpect(jsonPath("$.startTime").isEmpty());
    mockMvc.perform(delete(url).header("Authorization",owner)).andExpect(status().isOk());
  }

  @Test
  void dailyCalendarOrdersBothOwnersByTimeAfterAllDay() throws Exception {
    var first = authed.get(1L).getAccessToken();
    var second = authed.get(2L).getAccessToken();
    var date = "2027-02-05";
    var shared = Map.of("scheduleName", "산책", "scheduleDate", date, "repeatCycle", "NONREPEAT");
    var timed = new HashMap<String, Object>(shared);
    timed.put("personal", true);
    timed.put("allDay", false);
    timed.put("startTime", "19:00");
    long evening = createCalendarItem(first, timed);
    timed.put("startTime", "12:00");
    long lunch = createCalendarItem(second, timed);
    long allDay = createCalendarItem(first, shared);
    for (var viewer : List.of(first, second)) {
      mockMvc.perform(get("/schedules/calendar-daily").param("date", date).header("Authorization", viewer))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.schedules[0].scheduleResDto.id").value(allDay))
          .andExpect(jsonPath("$.schedules[1].scheduleResDto.id").value(lunch))
          .andExpect(jsonPath("$.schedules[2].scheduleResDto.id").value(evening));
    }
  }

  @Autowired
  private com.exciting.vvue.common.stream.StreamCapacity capacity;

  @Test
  void tasteNotificationStreamReturns429WhenAllUserSlotsAreBusy() throws Exception {
    var slots = java.util.stream.IntStream.range(0, 8).mapToObj(i -> capacity.acquire(1L)).toList();
    try {
      mockMvc.perform(get("/notify/stream").accept("text/event-stream")
              .header("Authorization", authed.get(1L).getAccessToken()))
          .andExpect(status().isTooManyRequests())
          .andExpect(result -> assertThat(result.getResponse().getContentAsByteArray()).isEmpty());
    } finally {
      slots.forEach(Runnable::run);
    }
  }
}
