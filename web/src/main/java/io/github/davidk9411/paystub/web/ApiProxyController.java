package io.github.davidk9411.paystub.web;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

/**
 * Same-origin proxy so the browser never talks to the API directly. The API stays internal
 * (ClusterIP in Kubernetes) and only this authenticated app can reach it.
 */
@RestController
@RequestMapping("/api/paystubs")
public class ApiProxyController {

    private final RestClient api;

    public ApiProxyController(WebProperties props) {
        this.api = RestClient.builder()
                .baseUrl(props.apiBaseUrl())
                .defaultStatusHandler(HttpStatusCode::isError, (req, res) -> { /* pass errors through */ })
                .build();
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<byte[]> list() {
        return passThrough(api.get().uri("/api/paystubs").retrieve().toEntity(byte[].class));
    }

    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<byte[]> get(@PathVariable UUID id) {
        return passThrough(api.get().uri("/api/paystubs/{id}", id).retrieve().toEntity(byte[].class));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<byte[]> upload(@RequestParam("file") MultipartFile file) throws IOException {
        String filename = file.getOriginalFilename() == null ? "paystub.pdf" : file.getOriginalFilename();
        var body = new LinkedMultiValueMap<String, Object>();
        body.add("file", new ByteArrayResource(file.getBytes()) {
            @Override
            public String getFilename() {
                return filename;
            }
        });
        return passThrough(api.post().uri("/api/paystubs")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(body)
                .retrieve()
                .toEntity(byte[].class));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<byte[]> delete(@PathVariable UUID id) {
        return passThrough(api.delete().uri("/api/paystubs/{id}", id).retrieve().toEntity(byte[].class));
    }

    /** Copy only status, content type and body; hop-by-hop headers from the API are dropped. */
    private static ResponseEntity<byte[]> passThrough(ResponseEntity<byte[]> upstream) {
        var builder = ResponseEntity.status(upstream.getStatusCode());
        MediaType type = upstream.getHeaders().getContentType();
        if (type != null) {
            builder.contentType(type);
        }
        return builder.body(upstream.getBody());
    }
}
