package com.exciting.vvue.user;

import com.exciting.vvue.auth.model.OAuthUserInfo;
import com.exciting.vvue.user.dto.MyProfileDto;
import com.exciting.vvue.user.dto.UserModifyDto;
import com.exciting.vvue.user.model.User;
import java.util.Optional;

public interface UserService {

  boolean existsById(Long userId);

  MyProfileDto getUserDto(Long userId);

  Optional<User> getByProviderAndProviderId(String provider, String providerId);

  User addOAuthUser(OAuthUserInfo oauthUser);

  void modifyUser(Long userId, UserModifyDto userModifyDto);

  void delete(Long userId);

  User getUserById(Long userId);

}
