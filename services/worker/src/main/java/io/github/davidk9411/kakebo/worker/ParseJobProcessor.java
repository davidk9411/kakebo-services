package io.github.davidk9411.kakebo.worker;

import io.github.davidk9411.kakebo.common.aws.KakeboStorage;
import io.github.davidk9411.kakebo.common.domain.Kakebo;
import io.github.davidk9411.kakebo.common.domain.KakeboRepository;
import io.github.davidk9411.kakebo.common.domain.KakeboUpload;
import io.github.davidk9411.kakebo.common.domain.KakeboUploadRepository;
import io.github.davidk9411.kakebo.common.domain.UploadStatus;
import io.github.davidk9411.kakebo.parser.NysOscKakeboParser;
import io.github.davidk9411.kakebo.parser.ParsedKakebo;
import io.github.davidk9411.kakebo.parser.KakeboParseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;
import java.util.UUID;

/**
 * Processes one upload. Idempotent: SQS is at-least-once, so the same id can arrive twice.
 * Logs only ids and statuses, never amounts or file contents.
 */
@Service
public class ParseJobProcessor {

    private static final Logger log = LoggerFactory.getLogger(ParseJobProcessor.class);

    private final KakeboUploadRepository uploads;
    private final KakeboRepository kakebos;
    private final KakeboStorage storage;
    private final NysOscKakeboParser parser = new NysOscKakeboParser();
    private final TransactionTemplate tx;
    private final WorkerProperties props;

    public ParseJobProcessor(KakeboUploadRepository uploads, KakeboRepository kakebos, KakeboStorage storage,
                             TransactionTemplate tx, WorkerProperties props) {
        this.uploads = uploads;
        this.kakebos = kakebos;
        this.storage = storage;
        this.tx = tx;
        this.props = props;
    }

    /**
     * @return true when the message can be deleted from the queue (done, failed permanently, or unknown id);
     * false when it should be retried (e.g. S3 or DB temporarily unavailable).
     */
    public boolean process(UUID uploadId) {
        Optional<String> key = tx.execute(status -> {
            KakeboUpload upload = uploads.findById(uploadId).orElse(null);
            if (upload == null || upload.getStatus() == UploadStatus.COMPLETED) {
                return Optional.<String>empty();
            }
            upload.markProcessing();
            return Optional.ofNullable(upload.getStorageKey());
        });
        if (key == null || key.isEmpty()) {
            log.info("Skipping upload {}: unknown, already completed, or no file", uploadId);
            return true;
        }

        byte[] pdf;
        try {
            pdf = storage.get(key.get());
        } catch (RuntimeException e) {
            log.warn("Could not download upload {}, will retry", uploadId, e);
            return false;
        }

        ParsedKakebo parsed;
        try {
            parsed = parser.parse(pdf);
        } catch (KakeboParseException e) {
            log.info("Upload {} could not be parsed: {}", uploadId, e.getMessage());
            tx.executeWithoutResult(s -> uploads.findById(uploadId).ifPresent(u -> u.markFailed(e.getMessage())));
            return true;
        }

        tx.executeWithoutResult(status -> {
            KakeboUpload upload = uploads.findById(uploadId).orElseThrow();
            kakebos.findByUploadId(uploadId).ifPresent(kakebos::delete); // re-parse replaces old result
            kakebos.flush();
            kakebos.save(Kakebo.from(upload, parsed));
            upload.markCompleted();
            if (props.deleteOriginalAfterParse()) {
                upload.clearStorageKey();
            }
        });

        if (props.deleteOriginalAfterParse()) {
            try {
                storage.delete(key.get());
            } catch (RuntimeException e) {
                // An S3 lifecycle rule should clean up anything left behind.
                log.warn("Parsed upload {} but could not delete the original PDF", uploadId, e);
            }
        }
        log.info("Upload {} parsed: {} items, validation {}", uploadId, parsed.items().size(),
                parsed.validation().ok() ? "ok" : "mismatch");
        return true;
    }
}
