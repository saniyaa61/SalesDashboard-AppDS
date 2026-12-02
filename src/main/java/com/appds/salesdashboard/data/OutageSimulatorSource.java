package com.appds.salesdashboard.data;

import com.appds.salesdashboard.model.SaleRecord;
import java.io.IOException;
import java.net.ConnectException;
import java.util.List;

/**
 * A "decorator": wraps another SalesSource and can pretend the network is down.
 * Lets us test offline mode without switching Wi-Fi off.
 *
 * Nothing else had to change to add this - that is the payoff of
 * depending on the SalesSource interface (D of SOLID, and O: open for extension).
 */
public class OutageSimulatorSource implements SalesSource {

    private final SalesSource inner;

    // volatile: set on the FX thread, read on the background thread
    private volatile boolean offline;

    public OutageSimulatorSource(SalesSource inner) {
        this.inner = inner;
    }

    public void setOffline(boolean offline) {
        this.offline = offline;
    }

    @Override
    public List<SaleRecord> fetch() throws IOException, InterruptedException {
        if (offline) {
            throw new ConnectException("Simulated outage (Test modes menu)");
        }
        return inner.fetch();
    }

    @Override
    public String describe() {
        return inner.describe();
    }
}
