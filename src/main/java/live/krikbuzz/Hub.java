package live.krikbuzz;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

@Configuration
@EnableWebSocket
class Sockets implements WebSocketConfigurer {
    private final Hub hub;
    Sockets(Hub hub) { this.hub = hub; }
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(hub,"/ws");
    }
}

@Component
class Hub extends TextWebSocketHandler {
    private final ObjectMapper json;
    private final Match match;
    private final ExecutorService writers = Executors.newFixedThreadPool(16);
    private final Map<String,Peer> peers = new ConcurrentHashMap<>();
    private static final int CACHE_SIZE = 512;
    private final Map<Long,TextMessage> recent = new ConcurrentHashMap<>();

    Hub(ObjectMapper json, Match match) {
        this.json = json;
        this.match = match;
        for (var b : match.page(Math.max(0,match.seq()-CACHE_SIZE),match.seq(),CACHE_SIZE))
            recent.put(b.seq(),encode(b));
        match.listen(this::publish);
    }
    @PreDestroy void close() { writers.shutdownNow(); }

    @Override public void afterConnectionEstablished(WebSocketSession socket) throws Exception {
        var params = UriComponentsBuilder.fromUri(socket.getUri()).build().getQueryParams();
        long since;
        try { since = Long.parseLong(params.getFirst("since") == null ? "0" : params.getFirst("since")); }
        catch (NumberFormatException ex) { since = -1; }
        synchronized (match) {
            if ("demo".equals(params.getFirst("matchId")) && since >= 0 && since <= match.seq()) {
                Peer peer = new Peer(socket, since, match.seq());
                peers.put(socket.getId(),peer);
                peer.schedule();
                return;
            }
        }
        socket.close(CloseStatus.BAD_DATA);
    }
    @Override public void afterConnectionClosed(WebSocketSession socket, CloseStatus status) {
        peers.remove(socket.getId());
    }
    void publish(Object event) {
        TextMessage payload = encode(event);
        if (event instanceof Cricket.Ball b) {
            recent.put(b.seq(),payload);
            recent.remove(b.seq()-CACHE_SIZE);
        } else if (event instanceof Map<?,?> update && "commentary".equals(update.get("type"))) {
            recent.computeIfPresent((Long)update.get("seq"),(seq,old) -> {
                try {
                    var node = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(old.getPayload());
                    node.put("commentary",(String)update.get("commentary"));
                    return encode(node);
                } catch (java.io.IOException ex) { return old; }
            });
        }
        for (Peer p : peers.values()) p.offer(payload);
    }
    private TextMessage encode(Object event) {
        try { return new TextMessage(json.writeValueAsBytes(event)); }
        catch (Exception ex) { throw new IllegalStateException(ex); }
    }
    // Exactly one writer drains a peer. Live events queue behind the fixed replay watermark.
    private final class Peer implements Runnable {
        private final WebSocketSession socket;
        private final long watermark;
        private long cursor;
        private final BlockingQueue<TextMessage> live = new ArrayBlockingQueue<>(256);
        private boolean running, overflow;
        Peer(WebSocketSession socket, long since, long watermark) {
            this.socket = socket; this.cursor = since; this.watermark = watermark;
        }
        synchronized void offer(TextMessage msg) {
            if (!live.offer(msg)) overflow = true;
            schedule();
        }
        synchronized void schedule() {
            if (!running) { running = true; writers.execute(this); }
        }
        public void run() {
            try {
                // Reuse encoded immutable frames across reconnects. Older or evicted
                // pages still come from MongoDB, with the same per-peer ordering.
                long stop = Math.min(cursor+64,watermark);
                while (cursor < stop) {
                    TextMessage frame = recent.get(cursor+1);
                    if (frame == null) break;
                    socket.sendMessage(frame);
                    cursor++;
                }
                if (cursor < stop) {
                    var page = match.page(cursor,stop,64);
                    if (page.isEmpty()) throw new IllegalStateException("Missing replay page");
                    for (var ball : page) {
                        if (ball.seq() != cursor + 1) throw new IllegalStateException("Gap in history");
                        socket.sendMessage(encode(ball));
                        cursor++;
                    }
                }
                if (cursor == watermark) {
                    TextMessage msg;
                    while ((msg = live.poll()) != null) socket.sendMessage(msg);
                }
                synchronized (this) {
                    if (overflow) throw new IllegalStateException("Slow consumer");
                    running = false;
                    if (cursor < watermark || !live.isEmpty()) schedule();
                }
            } catch (Exception ex) {
                peers.remove(socket.getId());
                try { socket.close(CloseStatus.SERVER_ERROR); } catch (Exception ignored) {}
            }
        }
    }
}
