package com.exciting.vvue.memory;

import org.mockito.Mockito;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import com.exciting.vvue.picture.service.CloudFrontService;
import com.exciting.vvue.auth.model.OAuthUserInfo;
import com.exciting.vvue.auth.service.KeycloakVerifier;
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
  void changeOneVisitThenAllWithoutOverwritingStaleSelections() throws Exception {
    var named = PlaceReqDto.builder().place_name("우리 카페").build();
    for (int i = 0; i < 2; i++) {
      var request = prepareReqMemory(i+1L, 0, i);
      request.getPlaceMemories().getFirst().setPlace(named);
      addMemoryTest(1L,request);
    }
    var original = getMemoryTest(1L,1L);
    var source = original.getPlaceMemories().getFirst().getPlace().getId();
    var url = "/memory-place/" + source;
    var token = authed.get(1L).getAccessToken();
    var a = Map.of("kakaoId",51,"name","성수","longitude",127,"latitude",37);
    var b = Map.of("kakaoId",52,"name","안국","longitude",127,"latitude",37);
    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(url+"/link")
        .header("Authorization",token).contentType("application/json").content(objectMapper.writeValueAsBytes(a)))
        .andExpect(status().isOk());
    var first = Map.of("memoryId",1,"placeId",51);
    var second = Map.of("memoryId",2,"placeId",51);
    var change = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(url+"/visits")
        .header("Authorization",token).contentType("application/json");
    mockMvc.perform(change.content(objectMapper.writeValueAsBytes(Map.of("scope","ONE","visits",List.of(first),"destination",b))))
        .andExpect(status().isOk());
    mockMvc.perform(get("/memory-place").header("Authorization",token))
        .andExpect(jsonPath("$.placeMemories.length()").value(2))
        .andExpect(jsonPath("$.placeMemories[0].linkedSources[0].visits.length()").value(2));
    mockMvc.perform(change.content(objectMapper.writeValueAsBytes(Map.of("scope","ALL","visits",List.of(first,second),"destination",a))))
        .andExpect(status().isConflict());
    mockMvc.perform(change.content(objectMapper.writeValueAsBytes(Map.of("scope","ALL","visits",
        List.of(Map.of("memoryId",1,"placeId",52),second),"destination",b)))).andExpect(status().isOk());
    mockMvc.perform(get("/memory-place").header("Authorization",token))
        .andExpect(jsonPath("$.placeMemories.length()").value(1))
        .andExpect(jsonPath("$.placeMemories[0].place.id").value("52"));
    mockMvc.perform(change.content(objectMapper.writeValueAsBytes(Map.of("scope","ONE","visits",List.of(Map.of("memoryId",1,"placeId",52))))))
        .andExpect(status().isOk());
    assertThat(getMemoryTest(1L,1L)).usingRecursiveComparison().isEqualTo(original);
  }

  @Test
  void linkingANamedPlaceKeepsOriginalMemoriesAndGroupsBothDatesForThisCouple() throws Exception {
    var named = PlaceReqDto.builder().place_name("동네 카페").build();
    var old = prepareReqMemory(1L, 0, 0);
    old.getPlaceMemories().get(0).setPlace(named);
    addMemoryTest(1L, old);
    addMemoryTest(2L, prepareReqMemory(2L, 0, 1));
    var original = getMemoryTest(1L, 1L);
    var source = original.getPlaceMemories().getFirst().getPlace().getId();
    var target = places.getFirst();
    var dest = objectMapper.writeValueAsBytes(Map.of("kakaoId", target.getId(),"name",target.getPlace_name(),
        "longitude",target.getX(),"latitude",target.getY()));
    var url = "/memory-place/" + source + "/link";
    jdbcTemplate.update("insert into user (id,nickname,provider,provider_id) values (3,'c','test-realm','c'),(4,'d','test-realm','d')");
    jdbcTemplate.update("insert into married (first_id,second_id) values (3,4)");
    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(url)
        .header("Authorization",sendLoginRequest(3L).getAccessToken()).contentType("application/json").content(dest))
        .andExpect(status().isNotFound());
    for (long viewer : List.of(1L,2L)) {
      var token = authed.get(viewer).getAccessToken();
      mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(url)
          .header("Authorization",token).contentType("application/json").content(dest)).andExpect(status().isOk());
      mockMvc.perform(get("/memory-place").header("Authorization",token)).andExpect(status().isOk())
          .andExpect(jsonPath("$.placeMemories.length()").value(1))
          .andExpect(jsonPath("$.placeMemories[0].place.id").value(target.getId()))
          .andExpect(jsonPath("$.placeMemories[0].memoryAtPlaceDtos.length()").value(2));
    }
    var token = authed.get(1L).getAccessToken();
    var replacement = objectMapper.readTree(dest).deepCopy();
    ((com.fasterxml.jackson.databind.node.ObjectNode) replacement).put("kakaoId", 98765);
    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(url)
        .param("previousKakaoId", target.getId().toString()).header("Authorization", token)
        .contentType("application/json").content(objectMapper.writeValueAsBytes(replacement))).andExpect(status().isOk());
    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(url)
        .param("previousKakaoId", target.getId().toString()).header("Authorization", token)).andExpect(status().isConflict());
    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(url)
        .param("previousKakaoId", "98765").header("Authorization", sendLoginRequest(3L).getAccessToken())).andExpect(status().isNotFound());
    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(url)
        .param("previousKakaoId", "98765").header("Authorization", token)).andExpect(status().isOk());
    assertThat(getMemoryTest(1L,1L)).usingRecursiveComparison().isEqualTo(original);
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

}
