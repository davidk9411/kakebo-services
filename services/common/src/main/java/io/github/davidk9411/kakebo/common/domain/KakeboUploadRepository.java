package io.github.davidk9411.kakebo.common.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface KakeboUploadRepository extends JpaRepository<KakeboUpload, UUID> {

    List<KakeboUpload> findTop100ByOrderByCreatedAtDesc();
}
