package com.exciting.vvue.taste;

import static org.assertj.core.api.Assertions.*;

import com.exciting.vvue.taste.TasteQuestion.Submission;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class TasteQuestionTest {
  private final TasteCatalog.Edition edition = TasteCatalog.readEdition();

  private TasteQuestion question(String id) {
    return edition.questions().stream().filter(q -> q.id().equals(id)).findFirst().orElseThrow();
  }

  @Test
  void catalogIsCompleteAndOrdered() {
    assertThat(edition.version()).isEqualTo(2);
    assertThat(edition.delivery().order()).hasSize(100).doesNotHaveDuplicates()
        .startsWith("Q114", "Q140", "Q088", "Q110", "Q004", "Q041", "Q101", "Q109")
        .containsExactlyInAnyOrderElementsOf(edition.questions().stream().map(TasteQuestion::id).toList());
  }

  @Test
  void orderOnlyMattersForRanksAndCustomTextReplacesTheChoice() {
    assertThat(question("Q088").validate(input("", "한마디", "Q088-C", "Q088-A", "Q088-D"))
        .choiceIds()).containsExactly("Q088-C", "Q088-A", "Q088-D");
    assertThat(question("Q004").validate(input("", "", "Q004-C", "Q004-A")).choiceIds())
        .containsExactly("Q004-A", "Q004-C");
    assertThat(question("Q001").validate(input("🌳".repeat(40), "🌸".repeat(80))).choiceIds())
        .isEmpty();
    assertThat(question("Q101").validate(input("", "", "Q101-E")).choiceIds())
        .containsExactly("Q101-E");
    String body = "  첫째 줄\n둘째 줄 😃  ";
    assertThat(question("Q114").validate(input(body, "")).body()).isEqualTo(body);
  }

  @Test
  void invalidIdsCountsBodiesAndNotesAreRejected() {
    reject("Q088", input("", "", "Q088-A", "Q088-B"));
    reject("Q088", input("", "", "Q088-A", "Q088-B", "Q088-A"));
    reject("Q088", input("", "", "Q088-A", "Q088-B", "Q001-C"));
    reject("Q004", input("", "", "Q004-A", "Q004-B", "Q004-C"));
    reject("Q004", input("", ""));
    reject("Q004", input("텍스트", ""));
    reject("Q101", input("", "", "4"));
    reject("Q001", input("동시에", "", "Q001-A"));
    reject("Q001", input(" ", ""));
    reject("Q001", input("🌳".repeat(41), ""));
    reject("Q001", input("", "이".repeat(81), "Q001-A"));
    reject("Q001", input("", "　", "Q001-A"));
    reject("Q001", input("", "", (String) null));
    reject("Q114", input("주관식", "한마디"));
    reject("Q114", input("주관식", "", "Q001-A"));
    reject("Q114", input("글".repeat(161), ""));
    reject("Q114", input("　\t\u00a0", ""));
    reject("Q114", new Submission(null, null, null));
  }

  private Submission input(String body, String note, String... choices) {
    return new Submission(Arrays.asList(choices), body, note);
  }

  private void reject(String id, Submission input) {
    assertThatThrownBy(() -> question(id).validate(input))
        .isInstanceOfSatisfying(ResponseStatusException.class,
            e -> assertThat(e.getStatusCode().value()).isEqualTo(400));
  }
}
