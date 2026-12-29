package com.campus.sample.controller;

import com.campus.sample.service.FileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class FileController {
    private final FileStorageService fileStorage;

    public FileController(FileStorageService fileStorage) {
        this.fileStorage = fileStorage;
    }

    @GetMapping("/api/files/{filename:.+}")
    public ResponseEntity<byte[]> get(@PathVariable String filename) {
        try {
            return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).body(fileStorage.read(filename));
        } catch (Exception e) {
            return ResponseEntity.notFound().build();
        }
    }
}
