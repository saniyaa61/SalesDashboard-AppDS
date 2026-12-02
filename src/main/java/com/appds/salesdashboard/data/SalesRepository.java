package com.appds.salesdashboard.data;

import com.appds.salesdashboard.model.SaleRecord;
import com.appds.salesdashboard.model.SalesSnapshot;
import java.io.IOException;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.net.http.HttpTimeoutException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Decides WHERE the data comes from:
 *   1. try the web service  -> on success, save an offline copy
 *   2. if the web fails     -> fall back to the offline copy
 *   3. if both fail         -> one clear error explaining both
 *
 * It only coordinates; the real work is done by the injected
 * SalesSource (network) and SalesCache (disk).
 */
public class SalesRepository {

    private final SalesSource source;
    private final SalesCache cache;

    public SalesRepository(SalesSource source, SalesCache cache) {
        this.source = source;
        this.cache = cache;
    }

    public SalesCache getCache() {
        return cache;
    }

    /**
     * @param status receives progress text (the Task passes updateMessage here)
     * @throws InterruptedException if cancelled - we do NOT fall back to the cache then
     */
    public LoadResult load(Consumer<String> status) throws IOException, InterruptedException {
        try {
            status.accept("Downloading sales from " + source.describe() + "…");
            List<SaleRecord> live = source.fetch();
            Instant now = Instant.now();

            status.accept("Saving an offline copy…");
            String warning = null;
            try {
                cache.save(live, now, source.describe());
            } catch (IOException saveError) {
                // Live data is still fine - just warn that offline mode won't have it
                warning = "Couldn't save offline copy: " + reason(saveError);
            }
            return new LoadResult(live, LoadResult.Origin.LIVE, now, warning);

        } catch (IOException webError) {
            status.accept("Web service unavailable - opening offline copy…");
            return loadFromCache(webError);
        }
    }

    private LoadResult loadFromCache(IOException webError) throws IOException {
        Optional<SalesSnapshot> snapshot;
        try {
            snapshot = cache.load();
        } catch (IOException cacheError) {
            IOException both = new IOException("Web service: " + reason(webError)
                    + "\nOffline copy: " + reason(cacheError), webError);
            both.addSuppressed(cacheError);
            throw both;
        }

        if (snapshot.isEmpty()) {
            throw new IOException("Web service: " + reason(webError)
                    + "\nOffline copy: none saved yet (load once while online).", webError);
        }

        SalesSnapshot s = snapshot.get();
        return new LoadResult(s.getRecords(), LoadResult.Origin.CACHE,
                Instant.parse(s.getSavedAt()), "Web service unavailable: " + reason(webError));
    }

    /** Turns an exception into a human sentence (some, like ConnectException, have a null message). */
    public static String reason(Throwable t) {
        if (t instanceof HttpTimeoutException) return "the server took too long to answer";
        if (t instanceof UnknownHostException) return "server name not found (are you offline?)";
        if (t instanceof ConnectException) {
            return t.getMessage() != null ? t.getMessage() : "could not connect (are you offline?)";
        }
        if (t.getMessage() != null) return t.getMessage();
        return t.getCause() != null ? reason(t.getCause()) : t.getClass().getSimpleName();
    }
}
