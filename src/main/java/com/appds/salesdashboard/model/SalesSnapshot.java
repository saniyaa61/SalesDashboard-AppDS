package com.appds.salesdashboard.model;

import java.util.List;

/**
 * What we write to disk: the records plus "envelope" details about them.
 * The extra fields let us check the file on load (count) and tell the
 * user how old an offline copy is (savedAt).
 */
public class SalesSnapshot {

    private int formatVersion = 1;       // lets a future version detect old files
    private String savedAt;              // ISO-8601 instant, e.g. 2026-12-01T10:52:03Z
    private String source;               // where the data originally came from
    private int count;                   // must equal records.size() - a cheap integrity check
    private List<SaleRecord> records;

    public SalesSnapshot() {             // for Gson
    }

    public SalesSnapshot(String savedAt, String source, List<SaleRecord> records) {
        this.savedAt = savedAt;
        this.source = source;
        this.records = records;
        this.count = records.size();
    }

    public int getFormatVersion() { return formatVersion; }
    public String getSavedAt() { return savedAt; }
    public String getSource() { return source; }
    public int getCount() { return count; }
    public List<SaleRecord> getRecords() { return records; }
}
