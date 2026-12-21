package com.exciting.vvue.taste;

import com.exciting.vvue.schedule.service.ScheduleTime;
import com.exciting.vvue.taste.TasteQuestion.Choice;
import com.exciting.vvue.taste.TasteQuestion.Kind;
import com.exciting.vvue.taste.TasteQuestion.Rule;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
class TasteCatalog implements ApplicationRunner {
  private final JdbcTemplate db;
  private final Edition edition = readEdition();

  record Delivery(String timeZone, List<String> weekdays, String localTime, List<String> order) {}
  record Edition(int version, Map<String, String> topics, Delivery delivery,
                 List<TasteQuestion> questions) {}

  static Edition readEdition() {
    var file = new ClassPathResource("taste/taste-questions.v2.json");
    try (var stream = file.getInputStream()) {
      Edition edition = new ObjectMapper().readValue(stream, Edition.class);
      var schedule = edition.delivery;
      var codes = new HashSet<String>();
      for (var question : edition.questions) {
        if (!edition.topics.containsKey(question.topic()) || !codes.add(question.id()))
          throw new IllegalArgumentException("Invalid taste catalog entry " + question.id());
      }
      if (codes.isEmpty() || schedule.order.size() != codes.size()
          || !codes.equals(new HashSet<>(schedule.order))
          || !schedule.timeZone.equals(ScheduleTime.ZONE)
          || !schedule.localTime.equals(TasteScheduler.TIME.toString())
          || !schedule.weekdays.equals(List.of(TasteScheduler.DAY.name())))
        throw new IllegalArgumentException("Invalid taste delivery schedule");
      return edition;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private record Version(long id, int revision, TasteQuestion question) {}

  // Capture all revisions together. Existing rounds never consult the current delivery order.
  private volatile Map<Long, Version> versions = Map.of();
  private List<Version> delivery;

  @Override
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public void run(ApplicationArguments args) {
    if (!db.queryForObject("select exists(select 1 from taste_question_version where revision=?)",
        Boolean.class, edition.version)) register();
    var stored = readVersions();
    var active = new HashMap<String, Version>();
    for (var version : stored.values()) {
      if (version.revision == edition.version) active.put(version.question.id(), version);
    }
    if (active.size() != edition.questions.size()
        || !edition.questions.stream().allMatch(q -> active.containsKey(q.id())
            && q.equals(active.get(q.id()).question)))
      throw new IllegalStateException("Published taste questions require a new revision");
    versions = stored;
    delivery = edition.delivery.order.stream().map(active::get).toList();
  }

  private void register() {
    // Multiple replicas can bootstrap the same immutable revision. Never overwrite content.
    db.batchUpdate("""
        insert into taste_question_version
          (question_code,revision,topic,prompt,note_title,kind,min_picks,max_picks,allow_custom,body_max,note_max)
        values(?,?,?,?,?,?,?,?,?,?,?) on duplicate key update id=id
        """, edition.questions.stream().map(q -> {
          var rule = q.answer();
          return new Object[]{q.id(), edition.version, q.topic(), q.prompt(), q.noteTitle(),
              rule.kind().name(), rule.minPicks(), rule.maxPicks(), rule.allowCustom(),
              rule.bodyMax(), rule.noteMax()};
        }).toList());

    var rows = new ArrayList<Object[]>();
    for (var q : edition.questions) {
      int order = 0;
      for (var option : q.choices()) {
        rows.add(new Object[]{option.id(), option.text(), option.emoji(), ++order,
            option.value(), q.id(), edition.version});
      }
    }
    db.batchUpdate("""
        insert into taste_option(version_id,option_code,label,emoji,display_order,scale_value)
        select id,?,?,?,?,? from taste_question_version where question_code=? and revision=?
        on duplicate key update label=label
        """, rows);
  }

  private Map<Long, Version> readVersions() {
    Map<Long, List<Choice>> choices = new HashMap<>();
    db.query("""
        select version_id,option_code,label,emoji,scale_value
        from taste_option order by version_id,display_order
        """, r -> {
          choices.computeIfAbsent(r.getLong(1), k -> new ArrayList<>())
              .add(new Choice(r.getString(2), r.getString(3), r.getString(4), r.getObject(5, Integer.class)));
        });
    Map<Long, Version> result = new HashMap<>();
    db.query("""
        select id,revision,question_code,topic,note_title,prompt,kind,min_picks,max_picks,
               allow_custom,body_max,note_max from taste_question_version
        """, r -> {
          long id = r.getLong("id");
          var rule = new Rule(Kind.valueOf(r.getString("kind")), r.getInt("min_picks"),
              r.getInt("max_picks"), r.getBoolean("allow_custom"), r.getInt("body_max"), r.getInt("note_max"));
          var question = new TasteQuestion(r.getString("question_code"), r.getString("topic"),
              r.getString("note_title"), r.getString("prompt"), rule, choices.getOrDefault(id, List.of()));
          result.put(id, new Version(id, r.getInt("revision"), question));
        });
    return Map.copyOf(result);
  }

  TasteQuestion question(long versionId) {
    // A newer release may publish while an older replica is still serving requests.
    if (!versions.containsKey(versionId)) versions = readVersions();
    return versions.get(versionId).question;
  }

  Optional<Long> next(Set<String> delivered) {
    return delivery.stream().filter(v -> !delivered.contains(v.question.id())).map(Version::id).findFirst();
  }
}
