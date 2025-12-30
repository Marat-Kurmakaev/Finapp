package com.example.finapp.web;

import com.example.finapp.service.BackupService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

@RestController
@RequestMapping("/api/backup")
public class BackupController {

    public record ExportResponse(String file) {}

    private static final Path BACKUP_FILE = Path.of("storage", "backup.json").toAbsolutePath().normalize();

    private final BackupService svc;

    public BackupController(BackupService svc) {
        this.svc = svc;
    }

    @PostMapping("/export")
    public ExportResponse export() {
        try {
            svc.exportTo(BACKUP_FILE);
            // Do not leak absolute server paths to clients.
            return new ExportResponse("storage/backup.json");
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Export failed");
        }
    }

    @PostMapping("/import")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void importBackup() {
        try {
            svc.importFrom(BACKUP_FILE);
        } catch (NoSuchFileException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "backup.json not found");
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Import failed");
        }
    }
}
