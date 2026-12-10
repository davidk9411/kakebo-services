package io.github.davidk9411.paystub.api;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/paystubs")
public class PaystubController {

    private static final byte[] PDF_MAGIC = "%PDF-".getBytes();

    private final PaystubService service;

    public PaystubController(PaystubService service) {
        this.service = service;
    }

    @PostMapping(consumes = "multipart/form-data")
    public ResponseEntity<PaystubDtos.UploadAccepted> upload(@RequestParam("file") MultipartFile file) throws IOException {
        if (file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File is empty");
        }
        byte[] bytes = file.getBytes();
        if (bytes.length < PDF_MAGIC.length || !Arrays.equals(bytes, 0, PDF_MAGIC.length, PDF_MAGIC, 0, PDF_MAGIC.length)) {
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Only PDF files are accepted");
        }
        var upload = service.accept(safeName(file.getOriginalFilename()), bytes);
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(new PaystubDtos.UploadAccepted(upload.getId(), upload.getStatus()));
    }

    @GetMapping
    public List<PaystubDtos.Summary> list() {
        return service.list();
    }

    @GetMapping("/{id}")
    public PaystubDtos.Detail get(@PathVariable UUID id) {
        return service.get(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        return service.delete(id) ? ResponseEntity.noContent().build() : ResponseEntity.notFound().build();
    }

    /** Keep only the base name, printable characters, max 255 chars. */
    static String safeName(String original) {
        if (original == null || original.isBlank()) {
            return "paystub.pdf";
        }
        String base = original.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1).replaceAll("[^\\w.\\- ()]", "_");
        return base.length() > 255 ? base.substring(0, 255) : base;
    }
}
