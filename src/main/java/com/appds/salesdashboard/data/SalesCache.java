package com.appds.salesdashboard.data;

import com.appds.salesdashboard.model.SaleRecord;
import com.appds.salesdashboard.model.SalesSnapshot;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;

/**
 * Saves / loads the last good download as a JSON file (offline copy).
 *
 * S of SOLID: this class has ONE job - persistence. It knows nothing
 * about HTTP, threads or the UI.
 *
 * Mitigations for save/load problems:
 *  - write to a temp file, then atomically rename -> a crash mid-save can't leave half a file
 *  - validate on load (JSON, count, every row) -> bad data never reaches the dashboard
 *  - quarantine a corrupt file (rename to *.corrupt-...) -> kept for inspection, not re-read forever
 */
public class SalesCache {

    private static final String FILE_NAME = "sales-cache.json";

    private final Path folder;
    private final Path file;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    // Default location: C:\Users\<you>\.salesdashboard\sales-cache.json
    public SalesCache() {
        this(Paths.get(System.getProperty("user.home"), ".salesdashboard"));
    }

    // Folder injectable, so a test could point it at a temp directory
    public SalesCache(Path folder) {
        this.folder = folder;
        this.file = folder.resolve(FILE_NAME);
    }

    public Path getFile() {
        return file;
    }

    public boolean exists() {
        return Files.exists(file);
    }

    /** Writes the records safely; throws IOException if the disk refuses. */
    public void save(List<SaleRecord> records, Instant savedAt, String source) throws IOException {
        Files.createDirectories(folder);
        SalesSnapshot snapshot = new SalesSnapshot(savedAt.toString(), source, records);

        // 1. write everything to a temporary file in the same folder
        Path temp = Files.createTempFile(folder, "sales-", ".tmp");
        try {
            try (Writer out = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                gson.toJson(snapshot, out);
            }
            // 2. swap it into place in one step
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);   // fallback (e.g. some network drives)
            }
        } finally {
            Files.deleteIfExists(temp);   // tidy up if anything above failed
        }
    }

    /**
     * Reads the offline copy.
     * @return empty if no copy has been saved yet
     * @throws IOException if the file is unreadable or invalid (it is quarantined first)
     */
    public Optional<SalesSnapshot> load() throws IOException {
        if (!Files.exists(file)) {
            return Optional.empty();
        }

        SalesSnapshot snapshot;
        try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            snapshot = gson.fromJson(in, SalesSnapshot.class);
        } catch (JsonParseException e) {
            throw quarantine("it is not valid JSON");
        }

        String problem = findProblem(snapshot);
        if (problem != null) {
            throw quarantine(problem);
        }
        return Optional.of(snapshot);
    }

    /** Removes the offline copy (used by the Test menu). */
    public boolean delete() throws IOException {
        return Files.deleteIfExists(file);
    }

    /** Deliberately damages the file so the recovery path can be demonstrated. */
    public void corruptForTesting() throws IOException {
        Files.createDirectories(folder);
        Files.writeString(file, "{ \"records\": [ this is not valid JSON", StandardCharsets.UTF_8);
    }

    // Returns a description of what is wrong, or null if the snapshot is fine
    private static String findProblem(SalesSnapshot s) {
        if (s == null) return "the file is empty";
        if (s.getRecords() == null || s.getRecords().isEmpty()) return "it contains no records";
        if (s.getCount() != s.getRecords().size()) {
            return "it should hold " + s.getCount() + " records but holds " + s.getRecords().size();
        }
        if (!s.getRecords().stream().allMatch(r -> r != null && r.isValid())) return "some rows are invalid";
        try {
            Instant.parse(s.getSavedAt());
        } catch (DateTimeParseException | NullPointerException e) {
            return "its timestamp is missing or unreadable";
        }
        return null;
    }

    // Renames the bad file out of the way and builds the error to report
    private IOException quarantine(String reason) {
        Path bad = folder.resolve("sales-cache.corrupt-" + System.currentTimeMillis() + ".json");
        try {
            Files.move(file, bad, StandardCopyOption.REPLACE_EXISTING);
            return new IOException("damaged (" + reason + "), so it was moved aside to " + bad.getFileName());
        } catch (IOException moveError) {
            return new IOException("damaged (" + reason + ") and could not be moved aside", moveError);
        }
    }
}
