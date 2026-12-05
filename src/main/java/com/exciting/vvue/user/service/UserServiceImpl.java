package com.exciting.vvue.user.service;

import com.exciting.vvue.auth.model.OAuthUserInfo;
import com.exciting.vvue.common.exception.ErrorCode;
import com.exciting.vvue.common.exception.VvueException;
import com.exciting.vvue.picture.model.Picture;
import com.exciting.vvue.picture.model.PictureUsedFor;
import com.exciting.vvue.picture.repository.PictureRepository;
import com.exciting.vvue.user.UserService;
import com.exciting.vvue.user.dto.MyProfileDto;
import com.exciting.vvue.user.dto.UserModifyDto;
import com.exciting.vvue.user.model.User;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@RequiredArgsConstructor
@Service
public class UserServiceImpl implements UserService {

  private final UserRepository userRepository;
  private final PictureRepository pictureRepository;

  @Override
  public boolean existsById(Long userId) {
    return userRepository.existsById(userId);
  }

  @Override
  public MyProfileDto getUserDto(Long userId) {
    User user = userRepository.findById(userId).orElseThrow(
        () -> new VvueException(ErrorCode.USER_NOT_FOUND)
    );
    return MyProfileDto.from(user);
  }

  @Override
  public Optional<User> getByProviderAndProviderId(String provider, String providerId) {
    return userRepository.findByProviderAndProviderId(provider, providerId);
  }

  @Override
  public User addOAuthUser(OAuthUserInfo oauthUser) {
    User newUser = User.builder()
        .email(oauthUser.getEmail())
        .provider(oauthUser.getProvider())
        .providerId(oauthUser.getProviderId())
        .nickname(oauthUser.getNickName())
        .build();
    return userRepository.save(newUser);
  }

  @Override
  @org.springframework.transaction.annotation.Transactional
  public void modifyUser(Long userId, UserModifyDto user) {
    log.debug(
        "modifyUser " + userId + " " + user.getGender() + " " + user.getNickname() + " "
            + user.getBirthday());
    User prev = userRepository.findById(userId).orElseThrow(
        () -> new VvueException(ErrorCode.USER_NOT_FOUND));
    Picture previousPicture = prev.getPicture();
    prev = modifyIfNotnull(prev, user);
    userRepository.save(prev);
    if (previousPicture != null && previousPicture != prev.getPicture())
      pictureRepository.markUnusedDeleted(java.util.List.of(previousPicture.getId()));
  }

  private User modifyIfNotnull(User prev, UserModifyDto user) {
    if (user.getPictureId() != null) {
      Picture newProfile = pictureRepository.lockOne(user.getPictureId())
          .filter(photo -> photo.belongsTo(PictureUsedFor.USER_PROFILE, prev.getId()))
          .orElseThrow(() -> new VvueException(ErrorCode.PICTURE_NOT_FOUND));
      prev.setPicture(newProfile);
    }
    if (user.getGender() != null) {
      prev.setGender(user.getGender());
    }
    if (user.getStatusMessage() != null) {
      String message = user.getStatusMessage().strip();
      prev.setStatusMessage(message.isEmpty() ? null : message);
    }
    if (user.getBirthday() != null) {
      prev.setBirthday(user.getBirthday());
    }
    if (user.getNickname() != null) {
      prev.setNickname(user.getNickname());
    }
    return prev;
  }

  @Override
  public void delete(Long userId) {
    User user = userRepository.findById(userId).orElseThrow(
        () -> new VvueException(ErrorCode.USER_NOT_FOUND));

    userRepository.delete(user);

  }

  @Override
  public User getUserById(Long userId) {
    User user = userRepository.findById(userId).orElseThrow(
        () -> new VvueException(ErrorCode.USER_NOT_FOUND));
    userRepository.save(user);
    return user;
  }


}