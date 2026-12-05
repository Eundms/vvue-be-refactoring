package com.exciting.vvue.picture.model;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.Where;

@Getter
@Setter
@Where(clause = "is_deleted = false")
@SQLDelete(sql = "UPDATE picture SET is_deleted = true WHERE id = ?")
@NoArgsConstructor
@Entity
public class Picture {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;
  private String url; //TODO : url /images/** 만 저장하도록 변경
  @Enumerated(EnumType.STRING)
  private AccessLevel accessLevel;
  private boolean isDeleted;

  public String getUrl() {
    return (isLocalObject() || isProfilePhoto()) ? "/back/api/pictures/content/" + id : url;
  }

  public boolean isLocalObject() {
    return url != null && url.startsWith("image/");
  }

  public String storageKey() {
    if (isLocalObject()) return url;
    if (url == null) return "";
    try {
      String path = java.net.URI.create(url).getPath();
      return path != null && path.startsWith("/image/") ? path.substring(1) : "";
    } catch (IllegalArgumentException invalid) {
      return "";
    }
  }

  public boolean isProfilePhoto() {
    return accessLevel == AccessLevel.PUBLIC && storageKey().startsWith("image/user/");
  }

  public boolean belongsTo(PictureUsedFor purpose, Long owner) {
    return owner != null && purpose.getAccessLevel() == accessLevel
        && storageKey().startsWith("image/" + purpose.getName() + "/" + owner + "/");
  }

  public String objectKey() {
    return url;
  }

  @Builder
  public Picture(Long id, String url, AccessLevel accessLevel, boolean isDeleted) {
    this.id = id;
    this.url = url;
    this.accessLevel = accessLevel;
    this.isDeleted = isDeleted;
  }

}
