package com.exciting.vvue.picture.service;

import com.exciting.vvue.common.exception.ErrorCode;
import com.exciting.vvue.common.exception.VvueException;
import com.exciting.vvue.picture.model.AccessLevel;
import com.exciting.vvue.picture.model.Picture;
import com.exciting.vvue.picture.repository.PictureRepository;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@RequiredArgsConstructor
@Service
public class PictureServiceImpl implements PictureService {

  private final PictureRepository pictureRepository;

  private final PictureAccess access;

  @Override
  public List<Long> insertMulti(List<String> filePaths, AccessLevel accessLevel)
       {
    List<Long> imagesIdList = new ArrayList<>();

    for (int i = 0; i < filePaths.size(); i++) {
      Picture newImage = Picture.builder()
          .url(filePaths.get(i))
          .accessLevel(accessLevel)
          .isDeleted(false)
          .build();
      Long id = pictureRepository.save(newImage).getId();
      imagesIdList.add(id);
    }

    return imagesIdList;
  }

  @Override
  public Long insertSingle(String filePath, AccessLevel accessLevel)
       {
    Picture newImage = Picture.builder()
        .url(filePath)
        .accessLevel(accessLevel)
        .isDeleted(false)
        .build();
    return pictureRepository.save(newImage).getId();
  }

  @Override
  public Picture getSingle(Long imageId) {
    return pictureRepository.findById(imageId).orElseThrow(() -> new VvueException(ErrorCode.PICTURE_NOT_FOUND));
  }

  @Override
  public void deleteSingle(Long pictureId)  {
    deleteMulti(List.of(pictureId));
  }

  @Override
  @org.springframework.transaction.annotation.Transactional
  public void deleteMulti(List<Long> ids) {
    Long user = com.exciting.vvue.auth.AuthContext.getUserId();
    if (ids == null || ids.isEmpty() || ids.stream().anyMatch(java.util.Objects::isNull))
      throw new VvueException(ErrorCode.FILE_DELETE_FAILED);
    var distinct = new java.util.LinkedHashSet<>(ids);
    var pictures = pictureRepository.lockForMemory(distinct);
    if (pictures.size() != distinct.size()) throw new VvueException(ErrorCode.PICTURE_NOT_FOUND);
    pictures.forEach(picture -> access.require(picture, user, false));
    pictureRepository.markUnusedDeleted(distinct);
  }
}
