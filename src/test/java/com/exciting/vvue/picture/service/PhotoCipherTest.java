package com.exciting.vvue.picture.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.exciting.vvue.auth.AuthContext;
import com.exciting.vvue.common.exception.VvueException;
import com.exciting.vvue.picture.LocalPictureController;
import com.exciting.vvue.picture.model.Picture;
import com.exciting.vvue.picture.repository.PictureRepository;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import java.util.Optional;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

class PhotoCipherTest {
  private static final String PATH = "image/married/12/test.webp";
  private static final String KEY = fixtureKey();

  private static String fixtureKey() {
    byte[] sequence = new byte[32];
    for (int i = 0; i < sequence.length; i++) sequence[i] = (byte) i;
    return Base64.getEncoder().encodeToString(sequence);
  }
  private static final String ENDPOINT = "http://photos:8333";
  private static final byte[] PHOTO = "RIFF0000WEBPtest".getBytes(StandardCharsets.US_ASCII);
  private final S3Client storage = mock(S3Client.class);
  private final PictureRepository repository = mock(PictureRepository.class);
  private final PictureAccess access = mock(PictureAccess.class);

  private PhotoCipher cipher(String mode) { return new PhotoCipher(mode, KEY, ENDPOINT); }

  @AfterEach void clear() { AuthContext.clear(); }

  @Test void invalidConfigurationDoesNotStart() {
    for (String key : new String[]{"", "INVALID!", "AAAA", KEY + "AAAA"})
      assertThatThrownBy(() -> new PhotoCipher("write", key, ENDPOINT)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new PhotoCipher("strict", KEY, "")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> cipher("unknown")).isInstanceOf(IllegalArgumentException.class);
    assertThat(new PhotoCipher("off", "", "").encryptWrites()).isFalse();
  }

  @Test void readsIndependentNodeCryptoFixture() throws IOException {
    // Generated using node:crypto with nonce 00..0b and UTF-8 PATH as AAD.
    byte[] stored = Base64.getDecoder().decode("VlZVRUVOQzEAAQIDBAUGBwgJCgs3arlvqrqyERFY2gPVRsRdnUQrndk=");
    assertThat(cipher("strict").decode(PATH, stored)).isEqualTo("photo".getBytes(StandardCharsets.UTF_8));
  }

  @Test void rollForwardAndBackThroughMixedObjects() throws IOException {
    var old = new PhotoCipher("off", "", "");
    var reader = cipher("read");
    var writer = cipher("write");
    var strict = cipher("strict");
    assertThat(reader.encryptWrites()).isFalse();
    assertThat(strict.encryptWrites()).isTrue();
    byte[] encrypted = writer.encrypt(PATH, PHOTO);
    assertThat(encrypted).hasSize(PHOTO.length + 36).isNotEqualTo(writer.encrypt(PATH, PHOTO));
    assertThat(old.decode(PATH, PHOTO)).isEqualTo(PHOTO);
    assertThat(reader.decode(PATH, PHOTO)).isEqualTo(PHOTO);
    assertThat(writer.decode(PATH, PHOTO)).isEqualTo(PHOTO);
    assertThat(reader.decode(PATH, encrypted)).isEqualTo(PHOTO);
    assertThat(writer.decode(PATH, encrypted)).isEqualTo(PHOTO);
    assertThat(strict.decode(PATH, encrypted)).isEqualTo(PHOTO);
    assertThatThrownBy(() -> old.decode(PATH, encrypted)).isInstanceOf(IOException.class);
    assertThatThrownBy(() -> strict.decode(PATH, PHOTO)).isInstanceOf(IOException.class);
  }

  @Test void rejectsCorruptionWrongKeyAndObjectSubstitution() throws IOException {
    var writer = cipher("write");
    byte[] encrypted = writer.encrypt(PATH, PHOTO);
    for (int offset : new int[]{0, 8, 20, encrypted.length - 1}) {
      byte[] damaged = encrypted.clone();
      damaged[offset] ^= 1;
      assertThatThrownBy(() -> writer.decode(PATH, damaged)).isInstanceOf(IOException.class);
    }
    var other = new PhotoCipher("strict", Base64.getEncoder().encodeToString(new byte[32]), ENDPOINT);
    assertThatThrownBy(() -> other.decode(PATH, encrypted)).isInstanceOf(IOException.class);
    assertThatThrownBy(() -> writer.decode(PATH + "2", encrypted)).isInstanceOf(IOException.class);
    assertThatThrownBy(() -> writer.decode(PATH, Arrays.copyOf(encrypted, 25))).isInstanceOf(IOException.class);
  }

  private PhotoObjectStore store(String mode) {
    var store = new PhotoObjectStore(storage, cipher(mode));
    ReflectionTestUtils.setField(store, "bucket", "photos");
    return store;
  }

  private LocalPictureController controller() {
    AuthContext.setUserId(22L);
    var picture = Picture.builder().id(3L).url(PATH).build();
    when(repository.findById(3L)).thenReturn(Optional.of(picture));
    return new LocalPictureController(repository, access, store("strict"));
  }

  private void download(byte[] stored, long length) {
    var response = GetObjectResponse.builder().contentType("image/webp").contentLength(length).build();
    when(storage.getObject(ArgumentMatchers.<Consumer<GetObjectRequest.Builder>>any()))
        .thenReturn(new ResponseInputStream<>(response, new ByteArrayInputStream(stored)));
  }

  @Test void ciphertextAtRestAndAuthenticatedResponse(@TempDir Path dir) throws IOException {
    var path = Files.write(dir.resolve("test.webp"), PHOTO);
    store("write").putWebp(PATH, path);
    var body = ArgumentCaptor.forClass(RequestBody.class);
    verify(storage).putObject(eq(PutObjectRequest.builder().bucket("photos").key(PATH)
        .contentType("image/webp").build()), body.capture());
    byte[] stored = body.getValue().contentStreamProvider().newStream().readAllBytes();
    assertThat(stored).startsWith("VVUEENC1".getBytes(StandardCharsets.US_ASCII)).isNotEqualTo(PHOTO);
    download(stored, stored.length);
    var response = new MockHttpServletResponse();
    controller().read(3L, response);
    verify(access).require(any(Picture.class), eq(22L), eq(true));
    assertThat(response.getContentType()).isEqualTo("image/webp");
    assertThat(response.getHeader("Cache-Control")).isEqualTo("private, no-store");
    assertThat(response.getContentAsByteArray()).isEqualTo(PHOTO);
    assertThat(response.getContentLength()).isEqualTo(PHOTO.length);
  }

  @Test void deniedOrLoggedOutUsersDoNotReachStorage() {
    var controller = controller();
    doThrow(VvueException.class).when(access).require(any(), eq(22L), eq(true));
    assertThatThrownBy(() -> controller.read(3L, new MockHttpServletResponse())).isInstanceOf(VvueException.class);
    AuthContext.clear();
    assertThatThrownBy(() -> controller.read(3L, new MockHttpServletResponse())).isInstanceOf(VvueException.class);
    verifyNoInteractions(storage);
  }

  @Test void invalidOrOversizedObjectNeverSendsPartialBytes() throws IOException {
    byte[] stored = cipher("strict").encrypt(PATH, PHOTO);
    stored[stored.length - 1] ^= 1;
    var controller = controller();
    for (long length : new long[]{stored.length, stored.length + 1, 51L << 20}) {
      download(stored, length);
      var response = new MockHttpServletResponse();
      assertThatThrownBy(() -> controller.read(3L, response)).isInstanceOf(IOException.class);
      assertThat(response.getContentAsByteArray()).isEmpty();
      assertThat(response.isCommitted()).isFalse();
    }
  }
}
