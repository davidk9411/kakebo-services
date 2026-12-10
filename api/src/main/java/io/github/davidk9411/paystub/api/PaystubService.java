package io.github.davidk9411.paystub.api;

import io.github.davidk9411.paystub.common.aws.ParseJobQueue;
import io.github.davidk9411.paystub.common.aws.PaystubStorage;
import io.github.davidk9411.paystub.common.domain.Paystub;
import io.github.davidk9411.paystub.common.domain.PaystubRepository;
import io.github.davidk9411.paystub.common.domain.PaystubUpload;
import io.github.davidk9411.paystub.common.domain.PaystubUploadRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PaystubService {

    private static final Logger log = LoggerFactory.getLogger(PaystubService.class);

    private final PaystubUploadRepository uploads;
    private final PaystubRepository paystubs;
    private final PaystubStorage storage;
    private final ParseJobQueue queue;

    public PaystubService(PaystubUploadRepository uploads, PaystubRepository paystubs,
                          PaystubStorage storage, ParseJobQueue queue) {
        this.uploads = uploads;
        this.paystubs = paystubs;
        this.storage = storage;
        this.queue = queue;
    }

    /**
     * 1) PDF to S3, 2) row in DB, 3) message to SQS. If enqueueing fails the upload is marked FAILED
     * so the UI does not wait forever.
     */
    public PaystubUpload accept(String filename, byte[] pdf) {
        UUID id = UUID.randomUUID();
        String key = "uploads/" + id + ".pdf";
        storage.put(key, pdf);
        PaystubUpload upload = uploads.save(new PaystubUpload(id, filename, key));
        try {
            queue.enqueue(id);
        } catch (RuntimeException e) {
            log.error("Failed to enqueue parse job for upload {}", id, e);
            upload.markFailed("Could not queue the parse job. Try again.");
            uploads.save(upload);
        }
        log.info("Accepted upload {} ({} bytes)", id, pdf.length);
        return upload;
    }

    @Transactional(readOnly = true)
    public List<PaystubDtos.Summary> list() {
        List<PaystubUpload> recent = uploads.findTop100ByOrderByCreatedAtDesc();
        Map<UUID, Paystub> byUpload = paystubs.findByUploadIdIn(recent.stream().map(PaystubUpload::getId).toList())
                .stream().collect(Collectors.toMap(p -> p.getUpload().getId(), Function.identity()));
        return recent.stream().map(u -> PaystubDtos.Summary.of(u, byUpload.get(u.getId()))).toList();
    }

    @Transactional(readOnly = true)
    public Optional<PaystubDtos.Detail> get(UUID id) {
        return uploads.findById(id).map(u -> new PaystubDtos.Detail(
                u.getId(), u.getOriginalFilename(), u.getStatus(), u.getErrorMessage(), u.getCreatedAt(),
                paystubs.findByUploadId(id).map(PaystubDtos.Result::of).orElse(null)));
    }

    /** Removes the parsed data and the original PDF (if it still exists). */
    @Transactional
    public boolean delete(UUID id) {
        Optional<PaystubUpload> upload = uploads.findById(id);
        if (upload.isEmpty()) {
            return false;
        }
        String key = upload.get().getStorageKey();
        paystubs.findByUploadId(id).ifPresent(paystubs::delete);
        uploads.delete(upload.get());
        if (key != null) {
            storage.delete(key);
        }
        log.info("Deleted upload {}", id);
        return true;
    }
}
