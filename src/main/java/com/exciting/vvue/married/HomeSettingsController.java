package com.exciting.vvue.married;

import com.exciting.vvue.auth.AuthContext;
import com.exciting.vvue.married.model.Married;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import com.exciting.vvue.married.model.HomePhotoPeriod;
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
  private final HomePhotoWriter homePhotos;
  private final com.exciting.vvue.schedule.ScheduleService schedules;
  private final jakarta.persistence.EntityManager entities;

  public record FeaturedDay(@NotBlank @Size(max = 40) String name, @NotNull LocalDate date) {}
  public record Settings(Long pictureId, LocalDate marriedDay, @Valid FeaturedDay day) {}

  public record Photo(String url, Instant startedAt, Instant endedAt) {}

  @GetMapping("/photos")
  @Transactional(readOnly = true)
  public List<Photo> photos() {
    Married couple = couples.getMarriedByUserIdWithDetails(AuthContext.getUserId());
    if (couple == null) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    List<Photo> result = new ArrayList<>();
    if (couple.getPicture() != null) {
      result.add(new Photo(couple.getPicture().getUrl(), couple.getHomePhotoSince(), null));
    }
    entities.createQuery("""
        select h from HomePhotoPeriod h join fetch h.picture
        where h.married.id = :coupleId order by h.id desc
        """, HomePhotoPeriod.class)
        .setParameter("coupleId", couple.getId()).getResultList()
        .forEach(h -> result.add(new Photo(h.getPicture().getUrl(), h.getStartedAt(), h.getEndedAt())));
    return result;
  }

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
      homePhotos.replace(couple, settings.pictureId());
    }
    if (settings.day() != null) {
      couple.setHomeDayName(settings.day().name().trim());
      couple.setHomeDayDate(settings.day().date());
    }
  }
}
