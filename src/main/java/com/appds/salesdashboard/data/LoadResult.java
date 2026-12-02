package com.appds.salesdashboard.data;

import com.appds.salesdashboard.model.SaleRecord;
import java.time.Instant;
import java.util.List;

/**
 * The answer to "load the sales": the records AND where/when they came from,
 * so the UI can honestly say "Live" or "Offline copy from 10:52".
 *
 * A record (Java 16+) = an immutable data class; Java writes the
 * constructor, getters (records(), origin()...), equals and toString.
 */
public record LoadResult(List<SaleRecord> records, Origin origin, Instant dataTime, String warning) {

    public enum Origin { LIVE, CACHE }

    public boolean hasWarning() {
        return warning != null && !warning.isBlank();
    }
}
