package com.exciting.vvue.auth.service;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.exciting.vvue.auth.model.OAuthUserInfo;
import com.exciting.vvue.user.model.User;
import com.exciting.vvue.user.service.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OAuthUserRegistrationServiceTest {

  private final UserRepository repository = mock(UserRepository.class);
  private final OAuthUserInfo identity = mock(OAuthUserInfo.class);
  private final OAuthUserRegistrationService service = new OAuthUserRegistrationService(repository);
  private final User existing = User.builder().id(42L).email("old@example.test").build();

  @Test
  void renewalRequiresTheSameExistingAccount() {
    assertSame(existing, service.requireExisting(identity, 42));
    org.junit.jupiter.api.Assertions.assertThrows(com.exciting.vvue.common.exception.VvueException.class,
        () -> service.requireExisting(identity, 43));
    when(repository.findByProviderAndProviderId("issuer", "account")).thenReturn(Optional.empty());
    org.junit.jupiter.api.Assertions.assertThrows(com.exciting.vvue.common.exception.VvueException.class,
        () -> service.requireExisting(identity, 42));
    verify(repository, never()).save(org.mockito.ArgumentMatchers.any());
  }

  @BeforeEach
  void loadExistingUser() {
    when(identity.getProvider()).thenReturn("issuer");
    when(identity.getProviderId()).thenReturn("account");
    when(repository.findByProviderAndProviderId("issuer", "account"))
        .thenReturn(Optional.of(existing));
  }

  @Test
  void changesOnlyTheEmailOfTheExistingAccountAfterVerification() {
    when(identity.getEmail()).thenReturn("new@example.test");
    when(identity.isEmailVerified()).thenReturn(true);

    assertSame(existing, service.registerIfNotExists(identity));
    verify(repository).updateEmail(42L, "new@example.test");
    verify(repository, never()).save(existing);
  }

  @Test
  void keepsTheExistingEmailWhenTheNewAddressIsUnverified() {
    when(identity.getEmail()).thenReturn("unverified@example.test");

    assertSame(existing, service.registerIfNotExists(identity));
    verify(repository, never()).updateEmail(42L, "unverified@example.test");
  }
}
