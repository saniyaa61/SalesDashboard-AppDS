package com.appds.salesdashboard.data;

import com.appds.salesdashboard.model.SaleRecord;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.lang.reflect.Type;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * Fetches sales from the WCF REST service (SGetSales) over HTTPS.
 * Uses Java 11+'s HttpClient instead of the older HttpURLConnection from Lab 13.
 */
public class WebSalesSource implements SalesSource {

    // NOTE : must be https - plain http returns a 302 redirect to https
    public static final String DEFAULT_URL = "https://webteach.ljmu.ac.uk/DashService/SGetSales";

    // TypeToken keeps the generic type List<SaleRecord> (lost to type erasure otherwise)
    private static final Type LIST_TYPE = new TypeToken<List<SaleRecord>>() { }.getType();

    private final URI uri;
    private final HttpClient client;
    private final Gson gson = new Gson();

    public WebSalesSource() {
        this(DEFAULT_URL);
    }

    public WebSalesSource(String url) {
        this.uri = URI.create(url);
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))          // give up if the server can't be reached
                .followRedirects(HttpClient.Redirect.NORMAL)     // follow 30x responses safely
                .build();
    }

    @Override
    public List<SaleRecord> fetch() throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(30))                 // whole request, incl. a slow server
                .header("Accept", "application/json")
                .GET()
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

        // Anything other than 200 OK is an error we report, not data we parse
        if (response.statusCode() != 200) {
            throw new IOException("Web service returned HTTP " + response.statusCode());
        }

        try {
            List<SaleRecord> records = gson.fromJson(response.body(), LIST_TYPE);
            if (records == null || records.isEmpty()) {
                throw new IOException("Web service returned no sales records");
            }
            // Drop any malformed rows (e.g. missing region, quarter 7) rather than crash later
            records.removeIf(r -> r == null || !r.isValid());
            return records;
        } catch (JsonParseException e) {
            throw new IOException("Web service returned invalid JSON", e);
        }
    }

    @Override
    public String describe() {
        return "web service (" + Objects.toString(uri.getHost()) + ")";
    }
}
