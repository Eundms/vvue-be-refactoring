package com.exciting.vvue.bucket;

import com.exciting.vvue.married.model.Married;
import jakarta.persistence.*;
import java.time.LocalDate;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(name = "bucket_item")
class BucketItem {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
  Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "married_id", nullable = false)
  @OnDelete(action = OnDeleteAction.CASCADE)
  Married couple;

  @Column(nullable = false)
  long authorId;

  @Column(nullable = false, length = 120)
  String title;

  @org.hibernate.annotations.JdbcType(com.exciting.vvue.common.persistence.CalendarDateJdbcType.class)
  LocalDate completedOn;

  @Version
  long version;

  protected BucketItem() {}

  BucketItem(Married couple, long author, String title) {
    this.couple = couple;
    this.authorId = author;
    this.title = title;
  }
}
