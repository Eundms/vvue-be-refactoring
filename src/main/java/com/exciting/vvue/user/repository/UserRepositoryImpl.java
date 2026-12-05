package com.exciting.vvue.user.repository;

import com.exciting.vvue.user.model.User;
import com.exciting.vvue.user.repository.jpa.UserJpaRepository;
import com.exciting.vvue.user.service.UserRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class UserRepositoryImpl implements UserRepository {

  private final UserJpaRepository userJpaRepository;

  @Override
  public User findByNickname(String nickname) {
    return userJpaRepository.findByNickname(nickname);
  }

  @Override
  public Optional<User> findByProviderAndProviderId(String provider, String providerId) {
    return userJpaRepository.findByProviderAndProviderId(provider, providerId);
  }

  @Override
  public Optional<User> findById(Long id) {
    return userJpaRepository.findById(id);
  }

  @Override
  public User getReferenceById(long userId) {
    return userJpaRepository.getReferenceById(userId);
  }

  @Override
  public User save(User prev) {
    return userJpaRepository.save(prev);
  }

  @Override
  public void updateEmail(Long id, String email) {
    userJpaRepository.updateEmail(id, email);
  }

  @Override
  public void delete(User user) {
    userJpaRepository.delete(user);
  }

  @Override
  public boolean existsById(Long userId) {
    return userJpaRepository.existsById(userId);
  }
}
