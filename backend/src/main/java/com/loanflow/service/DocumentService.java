package com.loanflow.service;

import com.loanflow.config.LoanFlowProperties;
import com.loanflow.dto.DocumentDto;
import com.loanflow.entity.Document;
import com.loanflow.entity.LoanApplication;
import com.loanflow.exception.FileTooLargeException;
import com.loanflow.exception.InvalidFileException;
import com.loanflow.exception.LoanNotFoundException;
import com.loanflow.exception.ResourceNotFoundException;
import com.loanflow.mapper.NotificationMapper;
import com.loanflow.repository.DocumentRepository;
import com.loanflow.repository.LoanApplicationRepository;
import com.loanflow.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Stores KYC documents on disk. File type is decided by magic bytes, never by the name or header the client sends. */
@Service
@RequiredArgsConstructor
public class DocumentService {

    private final DocumentRepository documentRepository;
    private final LoanApplicationRepository loanRepository;
    private final LoanAccessGuard guard;
    private final LoanFlowProperties properties;
    private final NotificationMapper mapper;

    enum DetectedType {
        PDF("application/pdf", "pdf", new byte[]{0x25, 0x50, 0x44, 0x46}),
        JPEG("image/jpeg", "jpg", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}),
        PNG("image/png", "png", new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47});

        final String mime;
        final String extension;
        final byte[] magic;

        DetectedType(String mime, String extension, byte[] magic) {
            this.mime = mime;
            this.extension = extension;
            this.magic = magic;
        }
    }

    @Transactional
    public DocumentDto upload(Long applicationId, MultipartFile file, UserPrincipal actor) {
        LoanApplication app = loanRepository.findById(applicationId).orElseThrow(() -> new LoanNotFoundException(applicationId));
        guard.requireView(app, actor);
        guard.requireOwner(app, actor);
        guard.requireEditable(app);

        if (file == null || file.isEmpty()) {
            throw new InvalidFileException("Please choose a file to upload");
        }
        long max = properties.storage().maxFileSizeBytes();
        if (file.getSize() > max) {
            throw new FileTooLargeException(max);
        }
        DetectedType type = detect(file);
        Path dir = root().resolve(String.valueOf(applicationId));
        Path target = dir.resolve(UUID.randomUUID() + "." + type.extension);
        try (InputStream in = file.getInputStream()) {
            Files.createDirectories(dir);
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new IllegalStateException("Could not store the document", e);
        }
        Document doc = documentRepository.save(Document.builder()
                .application(app)
                .fileName(sanitize(file.getOriginalFilename(), type))
                .fileType(type.mime)
                .fileSize(file.getSize())
                .storagePath(root().relativize(target).toString().replace('\\', '/'))
                .uploadedAt(Instant.now())
                .build());
        return mapper.toDto(doc);
    }

    @Transactional(readOnly = true)
    public List<DocumentDto> list(Long applicationId, UserPrincipal actor) {
        LoanApplication app = loanRepository.findById(applicationId).orElseThrow(() -> new LoanNotFoundException(applicationId));
        guard.requireView(app, actor);
        return documentRepository.findByApplicationIdOrderByUploadedAtDesc(applicationId).stream().map(mapper::toDto).toList();
    }

    @Transactional(readOnly = true)
    public StoredFile download(Long documentId, UserPrincipal actor) {
        Document doc = documentRepository.findById(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Document", documentId));
        guard.requireView(doc.getApplication(), actor);
        Path path = root().resolve(doc.getStoragePath()).normalize();
        if (!path.startsWith(root()) || !Files.exists(path)) {
            throw new ResourceNotFoundException("Document file", documentId);
        }
        return new StoredFile(new FileSystemResource(path), doc.getFileName(), doc.getFileType());
    }

    DetectedType detect(MultipartFile file) {
        try (InputStream in = file.getInputStream()) {
            byte[] head = in.readNBytes(8);
            for (DetectedType t : DetectedType.values()) {
                if (head.length >= t.magic.length && Arrays.equals(Arrays.copyOf(head, t.magic.length), t.magic)) {
                    return t;
                }
            }
        } catch (IOException e) {
            throw new InvalidFileException("The uploaded file could not be read");
        }
        throw new InvalidFileException("Only PDF, JPG or PNG files are accepted (the file content did not match)");
    }

    private Path root() {
        return Path.of(properties.storage().path()).toAbsolutePath().normalize();
    }

    private static String sanitize(String name, DetectedType type) {
        String base = name == null || name.isBlank() ? "document." + type.extension : Path.of(name).getFileName().toString();
        base = base.replaceAll("[^A-Za-z0-9._ -]", "_");
        return base.length() > 200 ? base.substring(base.length() - 200) : base;
    }

    public record StoredFile(Resource resource, String fileName, String contentType) {}
}
