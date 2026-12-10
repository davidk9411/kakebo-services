package io.github.davidk9411.kakebo.common.domain;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface KakeboRepository extends JpaRepository<Kakebo, UUID> {

    @EntityGraph(attributePaths = "items")
    Optional<Kakebo> findByUploadId(UUID uploadId);

    List<Kakebo> findByUploadIdIn(Collection<UUID> uploadIds);
}
