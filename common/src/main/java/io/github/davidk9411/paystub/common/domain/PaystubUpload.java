package io.github.davidk9411.paystub.common.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "paystub_upload")
public class PaystubUpload {

    @Id
    private UUID id;

    @Column(name = "original_filename", nullable = false)
    private String originalFilename;

    @Column(name = "storage_key")
    private String storageKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UploadStatus status;

    @Column(name = "error_message")
    private String errorMessage;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PaystubUpload() {
    }

    public PaystubUpload(UUID id, String originalFilename, String storageKey) {
        this.id = id;
        this.originalFilename = originalFilename;
        this.storageKey = storageKey;
        this.status = UploadStatus.UPLOADED;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public void markProcessing() {
        status = UploadStatus.PROCESSING;
        errorMessage = null;
    }

    public void markCompleted() {
        status = UploadStatus.COMPLETED;
        errorMessage = null;
    }

    public void markFailed(String message) {
        status = UploadStatus.FAILED;
        errorMessage = message == null ? null : message.substring(0, Math.min(message.length(), 1000));
    }

    public void clearStorageKey() {
        storageKey = null;
    }

    public UUID getId() {
        return id;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public UploadStatus getStatus() {
        return status;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
