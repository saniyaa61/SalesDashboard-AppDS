package com.appds.salesdashboard.concurrent;

import com.appds.salesdashboard.data.LoadResult;
import com.appds.salesdashboard.data.SalesRepository;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.concurrent.Service;
import javafx.concurrent.Task;

/**
 * Reusable JavaFX Service that loads sales on a background thread,
 * so the UI (JavaFX Application Thread) never freezes while waiting.
 *
 * The repository is passed in (constructor injection); this class only
 * handles threading, never where the data comes from.
 */
public class LoadSalesService extends Service<LoadResult> {

    private static final int SLOW_SECONDS = 5;

    private final SalesRepository repository;

    // When ticked in the UI, waits a few seconds first, imitating a sleepy server
    private final BooleanProperty simulateSlowNetwork = new SimpleBooleanProperty(false);

    public LoadSalesService(SalesRepository repository) {
        this.repository = repository;
    }

    public BooleanProperty simulateSlowNetworkProperty() {
        return simulateSlowNetwork;
    }

    // createTask() runs on the FX thread, so reading properties here is safe.
    // A Service creates a fresh Task every time it is started / restarted.
    @Override
    protected Task<LoadResult> createTask() {
        final boolean slow = simulateSlowNetwork.get();   // snapshot for the background thread

        return new Task<>() {
            @Override
            protected LoadResult call() throws Exception {
                // Everything in call() runs on a BACKGROUND thread: no UI code here.
                // updateMessage / updateProgress are the thread-safe way to report back.
                if (slow) {
                    for (int s = SLOW_SECONDS; s > 0; s--) {
                        updateMessage("Waiting for a slow server… " + s + "s");
                        updateProgress(SLOW_SECONDS - s, SLOW_SECONDS);
                        Thread.sleep(1000);                // cancel() interrupts this sleep
                    }
                }

                updateProgress(-1, 1);                     // -1 = indeterminate spinner
                LoadResult result = repository.load(this::updateMessage);   // method reference as a callback

                updateMessage("Received " + result.records().size() + " records");
                updateProgress(1, 1);
                return result;                             // becomes service.getValue()
            }
        };
    }
}
