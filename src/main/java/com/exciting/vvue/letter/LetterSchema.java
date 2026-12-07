package com.exciting.vvue.letter;

import jakarta.persistence.*;
import java.time.LocalDate;

// Package-private mappings support the same ddl-auto provisioning as existing VVUE tables.
@Entity
@Table(name = "event_campaign")
class EventCampaign {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  Long id;

  @Column(nullable = false, unique = true)
  String code;

  @Column(nullable = false)
  String themeKey;
}

@Entity
@Table(name = "event_banner")
class EventBanner {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  Long id;

  @OneToOne(optional = false)
  EventCampaign campaign;

  @Column(nullable = false)
  String title;
}

@Entity
@Table(
    name = "event_occurrence",
    uniqueConstraints =
        @UniqueConstraint(columnNames = {"campaign_id", "reference_date", "scope_id"}))
class EventOccurrence {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  Long id;

  @ManyToOne(optional = false)
  EventCampaign campaign;

  @Column(name = "reference_date", nullable = false)
  LocalDate referenceDate;

  // Zero denotes the global audience. A positive value identifies a couple.
  @Column(name = "scope_id", nullable = false)
  long scopeId;

  long bannerStartsAt, bannerEndsAt, submissionStartsAt, submissionEndsAt, opensAt;
}

@Entity
@Table(
    name = "event_letter",
    uniqueConstraints =
        @UniqueConstraint(columnNames = {"occurrence_id", "couple_id", "sender_id"}),
    indexes = {
      @Index(columnList = "sender_id,sent_at,id"),
      @Index(columnList = "recipient_id,sent_at,id")
    })
class EventLetter {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  Long id;

  @ManyToOne(optional = false)
  EventOccurrence occurrence;

  // Snapshot of the relationship: deleting a married row must preserve personal mail.
  @Column(name = "couple_id", nullable = false)
  long coupleId;

  @Column(name = "sender_id", nullable = false)
  long senderId;

  @Column(name = "recipient_id", nullable = false)
  long recipientId;

  String senderName, recipientName;

  @Column(nullable = false, length = 2000)
  String body;

  @Column(name = "sent_at", nullable = false)
  long sentAt;

  Long firstOpenedAt;
}
