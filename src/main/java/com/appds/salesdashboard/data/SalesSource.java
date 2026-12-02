package com.appds.salesdashboard.data;

import com.appds.salesdashboard.model.SaleRecord;
import java.io.IOException;
import java.util.List;

/**
 * Abstraction for "somewhere sales data comes from" (D of SOLID: Dependency Inversion).
 * The rest of the app depends on this interface, never on HTTP details,
 * so a web source, a cache, or test data can be swapped in freely.
 */
public interface SalesSource {

    /** Fetches every sales record. Blocking: call it from a background thread. */
    List<SaleRecord> fetch() throws IOException, InterruptedException;

    /** Human-readable name for status messages, e.g. "web service". */
    String describe();
}
