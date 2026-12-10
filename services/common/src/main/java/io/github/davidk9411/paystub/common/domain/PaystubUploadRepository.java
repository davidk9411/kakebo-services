package io.github.davidk9411.paystub.common.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PaystubUploadRepository extends JpaRepository<PaystubUpload, UUID> {

    List<PaystubUpload> findTop100ByOrderByCreatedAtDesc();
}
