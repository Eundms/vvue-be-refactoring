package com.exciting.vvue.married;

import com.exciting.vvue.married.model.HomePhotoPeriod;
import com.exciting.vvue.married.model.Married;
import com.exciting.vvue.picture.model.Picture;
import com.exciting.vvue.picture.model.PictureUsedFor;
import com.exciting.vvue.picture.repository.PictureRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
@RequiredArgsConstructor
public class HomePhotoWriter {
  private final PictureRepository pictures;
  private final EntityManager entities;

  // Both settings endpoints hold the couple's write lock before changing its photo.
  public void replace(Married couple, Long pictureId) {
    Picture previous = couple.getPicture();
    if (Objects.equals(previous == null ? null : previous.getId(), pictureId)) return;
    Picture next = pictureId == null ? null : pictures.lockOne(pictureId)
        .filter(photo -> photo.belongsTo(PictureUsedFor.MARRIED_RELATED, couple.getId()))
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    Instant now = Instant.now();
    if (previous != null) entities.persist(new HomePhotoPeriod(couple, now));
    couple.setPicture(next);
    couple.setHomePhotoSince(next == null ? null : now);
  }
}
