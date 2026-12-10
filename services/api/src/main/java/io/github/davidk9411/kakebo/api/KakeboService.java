package io.github.davidk9411.kakebo.api;

import io.github.davidk9411.kakebo.common.aws.ParseJobQueue;
import io.github.davidk9411.kakebo.common.aws.KakeboStorage;
import io.github.davidk9411.kakebo.common.domain.Kakebo;
import io.github.davidk9411.kakebo.common.domain.KakeboRepository;
import io.github.davidk9411.kakebo.common.domain.KakeboUpload;
import io.github.davidk9411.kakebo.common.domain.KakeboUploadRepository;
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
public class KakeboService {

    private static final Logger log = LoggerFactory.getLogger(KakeboService.class);

    private final KakeboUploadRepository uploads;
    private final KakeboRepository kakebos;
    private final KakeboStorage storage;
    private final ParseJobQueue queue;

    public KakeboService(KakeboUploadRepository uploads, KakeboRepository kakebos,
                          KakeboStorage storage, ParseJobQueue queue) {
        this.uploads = uploads;
        this.kakebos = kakebos;
        this.storage = storage;
        this.queue = queue;
    }

    /**
     * 1) PDF to S3, 2) row in DB, 3) message to SQS. If enqueueing fails the upload is marked FAILED
     * so the UI does not wait forever.
     */
    public KakeboUpload accept(String filename, byte[] pdf) {
        UUID id = UUID.randomUUID();
        String key = "uploads/" + id + ".pdf";
        storage.put(key, pdf);
        KakeboUpload upload = uploads.save(new KakeboUpload(id, filename, key));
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
    public List<KakeboDtos.Summary> list() {
        List<KakeboUpload> recent = uploads.findTop100ByOrderByCreatedAtDesc();
        Map<UUID, Kakebo> byUpload = kakebos.findByUploadIdIn(recent.stream().map(KakeboUpload::getId).toList())
                .stream().collect(Collectors.toMap(p -> p.getUpload().getId(), Function.identity()));
        return recent.stream().map(u -> KakeboDtos.Summary.of(u, byUpload.get(u.getId()))).toList();
    }

    @Transactional(readOnly = true)
    public Optional<KakeboDtos.Detail> get(UUID id) {
        return uploads.findById(id).map(u -> new KakeboDtos.Detail(
                u.getId(), u.getOriginalFilename(), u.getStatus(), u.getErrorMessage(), u.getCreatedAt(),
                kakebos.findByUploadId(id).map(KakeboDtos.Result::of).orElse(null)));
    }

    /** Removes the parsed data and the original PDF (if it still exists). */
    @Transactional
    public boolean delete(UUID id) {
        Optional<KakeboUpload> upload = uploads.findById(id);
        if (upload.isEmpty()) {
            return false;
        }
        String key = upload.get().getStorageKey();
        kakebos.findByUploadId(id).ifPresent(kakebos::delete);
        uploads.delete(upload.get());
        if (key != null) {
            storage.delete(key);
        }
        log.info("Deleted upload {}", id);
        return true;
    }
}
