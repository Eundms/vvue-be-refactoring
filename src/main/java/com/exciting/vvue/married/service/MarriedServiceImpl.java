package com.exciting.vvue.married.service;

import com.exciting.vvue.married.MarriedService;
import com.exciting.vvue.married.dto.MarriedModifyDto;
import com.exciting.vvue.married.dto.req.MarriedCreateDto;
import com.exciting.vvue.married.model.Married;
import com.exciting.vvue.picture.model.Picture;
import com.exciting.vvue.picture.model.PictureUsedFor;
import com.exciting.vvue.picture.repository.PictureRepository;
import com.exciting.vvue.user.model.User;
import com.exciting.vvue.user.service.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@RequiredArgsConstructor
@Service
public class MarriedServiceImpl implements MarriedService {

  private final MarriedRepository marriedRepository;
  private final UserRepository userRepository;
  private final com.exciting.vvue.married.HomePhotoWriter homePhotos;
  private final jakarta.persistence.EntityManager entities;

  @Override
  public Married getMarriedByUserIdWithDetails(Long id) {
    return marriedRepository.findByUserIdWithDetails(id);
  }

  @Override
  public Long getMarriedIdByUserId(Long userId) {
    return marriedRepository.findMarriedIdByUserId(userId);
  }

  @Override
  @Transactional
  public Long updateMarriedAndReturnId(Long userId, MarriedModifyDto marriedModifyDto) {
    Married couple = marriedRepository.findByUserIdWithDetails(userId);
    if (couple == null) throw new com.exciting.vvue.common.exception.VvueException(
        com.exciting.vvue.common.exception.ErrorCode.MARRIED_INFO_NOT_FOUND);
    entities.refresh(couple, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
    Long id = marriedModifyDto.getPictureId();
    homePhotos.replace(couple, id == null || id <= 0 ? null : id);
    couple.setMarriedDay(marriedModifyDto.getMarriedDay());
    return couple.getId();
  }

  @Override
  public Long createMarried(Long id, MarriedCreateDto marriedCreateDto) {
    User me = userRepository.findById(id).get();
    User partner = userRepository.findById(marriedCreateDto.getPartnerId()).get();
    Married married = Married.builder()
        .marriedDay(marriedCreateDto.getMarriedDay())
        .picture(null)
        .first(me)
        .second(partner)
        .build();
    Married created = marriedRepository.save(married);
    return created.getId();
  }

  @Override
  public int countByUserId(Long id) {
    return marriedRepository.countByUserId(id);
  }

  @Override
  public void deleteByUserId(Long userId) {
    marriedRepository.deleteByUserId(userId);
  }

  @Override
  public Long getSpouseId(Long userId) {
    return marriedRepository.findSpouseIdByUserId(userId);
  }

}
