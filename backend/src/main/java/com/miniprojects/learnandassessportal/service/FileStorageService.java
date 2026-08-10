package com.miniprojects.learnandassessportal.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.nio.file.*;
import java.util.UUID;
import java.util.Locale;

@Service
public class FileStorageService {

    // Whitelist of extensions safe to serve back to browsers. Anything else (jsp,
    // html, php, svg, ...) is rejected so uploaded content cannot become stored-XSS
    // or server-executable files when served from the uploads directory.
    private static final java.util.Set<String> ALLOWED_EXTENSIONS = java.util.Set.of(
            "jpg", "jpeg", "png", "gif", "webp", "bmp");

    private final Path fileStorageLocation;

    public FileStorageService(@Value("${app.file.storage-dir:uploads}") String storageDir) {
        this.fileStorageLocation = Paths.get(storageDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.fileStorageLocation);
        } catch (Exception ex) {
            throw new RuntimeException("Could not create upload directory.", ex);
        }
    }

    public String storeFile(MultipartFile file) {
        try {
            String ext = "";
            String origName = file.getOriginalFilename();
            if (origName != null && origName.contains(".")) {
                ext = origName.substring(origName.lastIndexOf("."));
                ext = ext.replaceAll("[^a-zA-Z0-9.]", "").toLowerCase(Locale.ROOT);
            }
            if (ext.startsWith(".")) {
                ext = ext.substring(1);
            }
            if (ext.isBlank() || !ALLOWED_EXTENSIONS.contains(ext)) {
                throw new IllegalArgumentException("Unsupported file type");
            }
            String fileName = UUID.randomUUID() + "_" + UUID.randomUUID() + "." + ext;
            Path targetLocation = this.fileStorageLocation.resolve(fileName);

            Files.copy(file.getInputStream(), targetLocation, StandardCopyOption.REPLACE_EXISTING);

            return fileName;
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new RuntimeException("Could not store file " + file.getOriginalFilename(), ex);
        }
    }

    public Path loadFile(String fileName) {
        Path file = this.fileStorageLocation.resolve(fileName).normalize();
        if (!file.startsWith(this.fileStorageLocation)) {
            throw new SecurityException("Invalid file path");
        }
        return file;
    }
}