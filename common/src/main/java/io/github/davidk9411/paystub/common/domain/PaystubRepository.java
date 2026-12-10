package io.github.davidk9411.paystub.common.domain;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaystubRepository extends JpaRepository<Paystub, UUID> {

    @EntityGraph(attributePaths = "items")
    Optional<Paystub> findByUploadId(UUID uploadId);

    List<Paystub> findByUploadIdIn(Collection<UUID> uploadIds);
}
