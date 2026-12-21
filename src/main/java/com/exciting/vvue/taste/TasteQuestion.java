package com.exciting.vvue.taste;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.HashSet;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public record TasteQuestion(String id, String topic, String noteTitle, String prompt,
                            Rule answer, List<Choice> choices) {
  public enum Kind { SINGLE, MULTI, RANK, TEXT, SCALE }

  public record Rule(Kind kind, int minPicks, int maxPicks, boolean allowCustom, int bodyMax,
                     int noteMax) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Choice(String id, String text, String emoji, Integer value) {}

  public record Submission(List<String> choiceIds, String body, String note) {}

  public record Answer(List<String> choiceIds, String body, String note, boolean deleted) {
    static Answer removed() {
      return new Answer(List.of(), "", "", true);
    }
  }

  public TasteQuestion {
    choices = List.copyOf(choices);
    var codes = new HashSet<String>();
    var values = new HashSet<Integer>();
    for (Choice c : choices) {
      if (!c.id.startsWith(id + "-") || !codes.add(c.id) || blank(c.text) || blank(c.emoji)
          || (answer.kind == Kind.SCALE
              ? c.value == null || c.value < 1 || c.value > 5 || !values.add(c.value)
              : c.value != null)) {
        throw new IllegalArgumentException("Invalid taste option for " + id);
      }
    }
    boolean valid = switch (answer.kind) {
      case TEXT -> choices.isEmpty() && answer.minPicks == 0 && answer.maxPicks == 0
          && !answer.allowCustom && answer.bodyMax > 0 && answer.noteMax == 0;
      case SINGLE -> answer.minPicks == 1 && answer.maxPicks == 1
          && answer.allowCustom == (answer.bodyMax > 0);
      case MULTI, RANK -> answer.minPicks > 0 && !answer.allowCustom && answer.bodyMax == 0;
      case SCALE -> choices.size() == 5 && answer.minPicks == 1 && answer.maxPicks == 1
          && !answer.allowCustom && answer.bodyMax == 0;
    };
    if (!valid || blank(id) || blank(prompt) || blank(noteTitle)
        || answer.minPicks > answer.maxPicks || answer.maxPicks > choices.size()
        || answer.bodyMax < 0 || answer.bodyMax > 160 || answer.noteMax < 0 || answer.noteMax > 80) {
      throw new IllegalArgumentException("Invalid taste question " + id);
    }
  }

  Answer validate(Submission submission) {
    var picks = submission.choiceIds;
    var body = submission.body;
    var note = submission.note;
    if (picks == null || body == null || note == null
        || body.codePointCount(0, body.length()) > answer.bodyMax
        || note.codePointCount(0, note.length()) > answer.noteMax
        || !note.isEmpty() && blank(note)) throw invalid();

    if (answer.kind == Kind.TEXT || answer.allowCustom && !body.isEmpty()) {
      if (!picks.isEmpty() || blank(body)) throw invalid();
      return new Answer(List.of(), body, note, false);
    }

    if (!body.isEmpty() || picks.size() < answer.minPicks || picks.size() > answer.maxPicks)
      throw invalid();
    var displayOrder = choices.stream().map(Choice::id).filter(picks::contains).toList();
    // Exactly one match for every input excludes unknown, repeated and null IDs.
    if (displayOrder.size() != picks.size()) throw invalid();
    return new Answer(answer.kind == Kind.RANK ? List.copyOf(picks) : displayOrder, "", note, false);
  }

  private static boolean blank(String value) {
    return value == null || value.codePoints().allMatch(
        c -> Character.isWhitespace(c) || Character.isSpaceChar(c));
  }

  private static ResponseStatusException invalid() {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST);
  }
}
