package com.exciting.vvue.taste;

import com.exciting.vvue.married.model.Married;
import com.exciting.vvue.user.model.User;
import jakarta.persistence.*;
import java.io.Serializable;
import org.hibernate.annotations.Check;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

// ddl-auto installations use the same constraints as V23. The composite foreign keys keep
// every choice, answer and round on the originally published revision.
@Entity
@Table(name = "taste_question_version", uniqueConstraints = {
    @UniqueConstraint(name = "uq_taste_revision", columnNames = {"question_code", "revision"}),
    @UniqueConstraint(name = "uq_taste_version_code", columnNames = {"id", "question_code"})
})
class TasteQuestionVersion {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
  @Column(nullable = false, length = 32) String questionCode;
  int revision;
  @Column(nullable = false, length = 32) String topic;
  @Column(nullable = false) String prompt;
  @Column(nullable = false) String noteTitle;
  @Column(nullable = false, length = 16) String kind;
  int minPicks, maxPicks;
  boolean allowCustom;
  int bodyMax, noteMax;
}

@Entity
@Table(name = "taste_option", uniqueConstraints = {
    @UniqueConstraint(name = "uq_taste_display", columnNames = {"version_id", "display_order"}),
    @UniqueConstraint(name = "uq_taste_scale", columnNames = {"version_id", "scale_value"})
})
class TasteOption {
  @Embeddable
  record Key(@Column(name = "version_id") long versionId,
             @Column(name = "option_code", length = 40) String optionCode) implements Serializable {}

  @EmbeddedId Key id;
  @ManyToOne(optional = false)
  @JoinColumn(name = "version_id", insertable = false, updatable = false,
      foreignKey = @ForeignKey(name = "fk_taste_option_version"))
  TasteQuestionVersion version;
  @Column(nullable = false) String label;
  @Column(nullable = false, length = 32) String emoji;
  int displayOrder;
  Integer scaleValue;
}

@Entity
@Table(name = "taste_round", uniqueConstraints = {
    @UniqueConstraint(name = "uq_taste_slot", columnNames = {"married_id", "issued_at"}),
    @UniqueConstraint(name = "uq_taste_question", columnNames = {"married_id", "question_code"}),
    @UniqueConstraint(name = "uq_taste_round_version", columnNames = {"id", "version_id"})
})
class TasteRound {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
  @ManyToOne(optional = false)
  @JoinColumn(name = "married_id", foreignKey = @ForeignKey(name = "fk_taste_couple"))
  @OnDelete(action = OnDeleteAction.CASCADE)
  Married married;
  @ManyToOne(optional = false)
  @JoinColumn(name = "version_id", foreignKey = @ForeignKey(name = "fk_taste_question",
      foreignKeyDefinition = "foreign key (version_id, question_code) references taste_question_version(id, question_code)"))
  TasteQuestionVersion version;
  @Column(nullable = false, length = 32) String questionCode;
  long issuedAt;
  Long revealedAt;
}

@Entity
@Table(name = "taste_answer", uniqueConstraints = {
    @UniqueConstraint(name = "uq_taste_author", columnNames = {"round_id", "author_id"}),
    @UniqueConstraint(name = "uq_taste_answer_version", columnNames = {"id", "version_id"})
})
class TasteAnswer {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
  @ManyToOne(optional = false)
  @JoinColumn(name = "round_id", foreignKey = @ForeignKey(name = "fk_taste_round",
      foreignKeyDefinition = "foreign key (round_id, version_id) references taste_round(id, version_id) on delete cascade"))
  TasteRound round;
  @Column(name = "version_id", nullable = false) long versionId;
  @ManyToOne(optional = false)
  @JoinColumn(name = "author_id", foreignKey = @ForeignKey(name = "fk_taste_author"))
  User author;
  @Column(nullable = false, length = 160) String body;
  @Column(nullable = false, length = 80) String note;
  long submittedAt, updatedAt;
  Long deletedAt;
}

@Entity
@Table(name = "taste_answer_item", uniqueConstraints =
    @UniqueConstraint(name = "uq_taste_rank", columnNames = {"answer_id", "rank_no"}))
@Check(name = "ck_taste_rank", constraints = "rank_no is null or rank_no >= 1")
class TasteAnswerItem {
  @Embeddable
  record Key(@Column(name = "answer_id") long answerId,
             @Column(name = "option_code", length = 40) String optionCode) implements Serializable {}

  @EmbeddedId Key id;
  @Column(name = "version_id", nullable = false) long versionId;
  Integer rankNo;
  @ManyToOne(optional = false)
  @JoinColumn(name = "answer_id", insertable = false, updatable = false, foreignKey =
      @ForeignKey(name = "fk_taste_answer", foreignKeyDefinition =
          "foreign key (answer_id, version_id) references taste_answer(id, version_id) on delete cascade"))
  TasteAnswer answer;
  @ManyToOne(optional = false)
  @JoinColumns(value = {
      @JoinColumn(name = "version_id", referencedColumnName = "version_id", insertable = false, updatable = false),
      @JoinColumn(name = "option_code", referencedColumnName = "option_code", insertable = false, updatable = false)
  }, foreignKey = @ForeignKey(name = "fk_taste_option"))
  TasteOption option;
}
