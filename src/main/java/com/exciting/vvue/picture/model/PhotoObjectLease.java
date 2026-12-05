package com.exciting.vvue.picture.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

@Entity
@Table(indexes = @Index(name = "idx_photo_lease_check", columnList = "check_after"))
public class PhotoObjectLease {
  @Id private String objectKey;
  private String pictureUrl;
  @jakarta.persistence.Column(name = "check_after", nullable = false)
  private long checkAfter;

  protected PhotoObjectLease() {}

  public PhotoObjectLease(String objectKey, String pictureUrl, long checkAfter) {
    this.objectKey = objectKey;
    this.pictureUrl = pictureUrl;
    this.checkAfter = checkAfter;
  }

  public String pictureUrl() { return pictureUrl; }

  public boolean due() { return checkAfter <= java.time.Instant.now().getEpochSecond(); }
  public void defer(long time) { checkAfter = time; }
}
