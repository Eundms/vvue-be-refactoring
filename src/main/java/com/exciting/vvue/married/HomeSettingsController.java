package com.exciting.vvue.married;

import com.exciting.vvue.auth.AuthContext;
import com.exciting.vvue.married.model.Married;
import com.exciting.vvue.picture.repository.PictureRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequiredArgsConstructor
@RequestMapping("/married/home")
public class HomeSettingsController {
  private final MarriedService couples;
  private final PictureRepository pictures;
  private final com.exciting.vvue.schedule.ScheduleService schedules;
  private final jakarta.persistence.EntityManager entities;

  public record FeaturedDay(@NotBlank @Size(max = 40) String name, @NotNull LocalDate date) {}
  public record Settings(Long pictureId, LocalDate marriedDay, @Valid FeaturedDay day) {}

  @PatchMapping
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Transactional
  public void update(@RequestBody @Valid Settings settings) {
    Married couple = couples.getMarriedByUserIdWithDetails(AuthContext.getUserId());
    if (couple == null) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    entities.refresh(couple, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
    if (settings.marriedDay() != null && !settings.marriedDay().equals(couple.getMarriedDay())) {
      couple.setMarriedDay(settings.marriedDay());
      schedules.addAnniversaryAndBirthday(couple.getId());
    }
    if (settings.pictureId() != null) {
      var previous = couple.getPicture();
      couple.setPicture(pictures.lockOne(settings.pictureId())
          .filter(photo -> photo.belongsTo(com.exciting.vvue.picture.model.PictureUsedFor.MARRIED_RELATED, couple.getId()))
          .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
      if (previous != null && previous != couple.getPicture())
        pictures.markUnusedDeleted(java.util.List.of(previous.getId()));
    }
    if (settings.day() != null) {
      couple.setHomeDayName(settings.day().name().trim());
      couple.setHomeDayDate(settings.day().date());
    }
  }
}
