package io.github.davidk9411.paystub.worker;

import io.github.davidk9411.paystub.common.aws.PaystubStorage;
import io.github.davidk9411.paystub.common.domain.Paystub;
import io.github.davidk9411.paystub.common.domain.PaystubRepository;
import io.github.davidk9411.paystub.common.domain.PaystubUpload;
import io.github.davidk9411.paystub.common.domain.PaystubUploadRepository;
import io.github.davidk9411.paystub.common.domain.UploadStatus;
import io.github.davidk9411.paystub.parser.NysOscPaystubParser;
import io.github.davidk9411.paystub.parser.ParsedPaystub;
import io.github.davidk9411.paystub.parser.PaystubParseException;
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

    private final PaystubUploadRepository uploads;
    private final PaystubRepository paystubs;
    private final PaystubStorage storage;
    private final NysOscPaystubParser parser = new NysOscPaystubParser();
    private final TransactionTemplate tx;
    private final WorkerProperties props;

    public ParseJobProcessor(PaystubUploadRepository uploads, PaystubRepository paystubs, PaystubStorage storage,
                             TransactionTemplate tx, WorkerProperties props) {
        this.uploads = uploads;
        this.paystubs = paystubs;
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
            PaystubUpload upload = uploads.findById(uploadId).orElse(null);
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

        ParsedPaystub parsed;
        try {
            parsed = parser.parse(pdf);
        } catch (PaystubParseException e) {
            log.info("Upload {} could not be parsed: {}", uploadId, e.getMessage());
            tx.executeWithoutResult(s -> uploads.findById(uploadId).ifPresent(u -> u.markFailed(e.getMessage())));
            return true;
        }

        tx.executeWithoutResult(status -> {
            PaystubUpload upload = uploads.findById(uploadId).orElseThrow();
            paystubs.findByUploadId(uploadId).ifPresent(paystubs::delete); // re-parse replaces old result
            paystubs.flush();
            paystubs.save(Paystub.from(upload, parsed));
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
