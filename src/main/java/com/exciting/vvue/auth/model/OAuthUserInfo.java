package com.exciting.vvue.auth.model;

public interface OAuthUserInfo {

  String getProviderId();

  String getProvider();

  String getEmail();

  String getNickName();

  default boolean isEmailVerified() {
    return false;
  }

}
