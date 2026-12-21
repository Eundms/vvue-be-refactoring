-- UTC epoch milliseconds, as in event_letter. The catalog is registered by TasteCatalog.
CREATE TABLE IF NOT EXISTS taste_question_version (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  question_code VARCHAR(32) NOT NULL,
  revision INT NOT NULL,
  topic VARCHAR(32) NOT NULL,
  prompt VARCHAR(255) NOT NULL,
  note_title VARCHAR(255) NOT NULL,
  kind VARCHAR(16) NOT NULL,
  min_picks INT NOT NULL,
  max_picks INT NOT NULL,
  allow_custom BOOLEAN NOT NULL,
  body_max INT NOT NULL,
  note_max INT NOT NULL,
  UNIQUE KEY uq_taste_revision (question_code, revision),
  UNIQUE KEY uq_taste_version_code (id, question_code)
) DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS taste_option (
  version_id BIGINT NOT NULL,
  option_code VARCHAR(40) NOT NULL,
  label VARCHAR(255) NOT NULL,
  emoji VARCHAR(32) NOT NULL,
  display_order INT NOT NULL,
  scale_value INT,
  PRIMARY KEY (version_id, option_code),
  UNIQUE KEY uq_taste_display (version_id, display_order),
  UNIQUE KEY uq_taste_scale (version_id, scale_value),
  CONSTRAINT fk_taste_option_version FOREIGN KEY (version_id) REFERENCES taste_question_version(id)
) DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS taste_round (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  married_id BIGINT NOT NULL,
  question_code VARCHAR(32) NOT NULL,
  version_id BIGINT NOT NULL,
  issued_at BIGINT NOT NULL,
  revealed_at BIGINT,
  UNIQUE KEY uq_taste_slot (married_id, issued_at),
  UNIQUE KEY uq_taste_question (married_id, question_code),
  UNIQUE KEY uq_taste_round_version (id, version_id),
  CONSTRAINT fk_taste_couple FOREIGN KEY (married_id) REFERENCES married(id) ON DELETE CASCADE,
  CONSTRAINT fk_taste_question FOREIGN KEY (version_id, question_code)
    REFERENCES taste_question_version(id, question_code)
) DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS taste_answer (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  round_id BIGINT NOT NULL,
  version_id BIGINT NOT NULL,
  author_id BIGINT NOT NULL,
  body VARCHAR(160) NOT NULL,
  note VARCHAR(80) NOT NULL,
  submitted_at BIGINT NOT NULL,
  updated_at BIGINT NOT NULL,
  deleted_at BIGINT,
  UNIQUE KEY uq_taste_author (round_id, author_id),
  UNIQUE KEY uq_taste_answer_version (id, version_id),
  CONSTRAINT fk_taste_author FOREIGN KEY (author_id) REFERENCES user(id),
  CONSTRAINT fk_taste_round FOREIGN KEY (round_id, version_id)
    REFERENCES taste_round(id, version_id) ON DELETE CASCADE
) DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS taste_answer_item (
  answer_id BIGINT NOT NULL,
  option_code VARCHAR(40) NOT NULL,
  version_id BIGINT NOT NULL,
  rank_no INT,
  PRIMARY KEY (answer_id, option_code),
  UNIQUE KEY uq_taste_rank (answer_id, rank_no),
  CONSTRAINT ck_taste_rank CHECK (rank_no IS NULL OR rank_no >= 1),
  CONSTRAINT fk_taste_answer FOREIGN KEY (answer_id, version_id)
    REFERENCES taste_answer(id, version_id) ON DELETE CASCADE,
  CONSTRAINT fk_taste_option FOREIGN KEY (version_id, option_code)
    REFERENCES taste_option(version_id, option_code)
) DEFAULT CHARSET=utf8mb4;
