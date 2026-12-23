package live.krikbuzz.service;

import java.util.function.Consumer;
import java.util.function.LongConsumer;
import live.krikbuzz.model.Ball;
import org.springframework.stereotype.Component;

/**
 * Shared ordering boundary for the single demo match. The simulator holds this
 * monitor through the insert and broadcast. Picks and new peers use it too.
 */
@Component
public class MatchFeed {
    private volatile Ball latest;
    private Consumer<Object> listener = event -> {};

    Ball latest() {
        return latest;
    }

    void setLatest(Ball ball) {
        latest = ball;
    }

    public synchronized void listen(Consumer<Object> listener) {
        this.listener = listener;
    }

    synchronized void publish(Object event) {
        listener.accept(event);
    }

    // Install the peer before a new delivery can advance the replay watermark.
    public synchronized boolean register(long since, LongConsumer install) {
        long watermark = latest.seq();
        if (since < 0 || since > watermark) return false;
        install.accept(watermark);
        return true;
    }
}
