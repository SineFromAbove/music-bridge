package io.github.sinefromabove.musicbridge;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Short-lived, one-use search results. Does not restore prepared searches across restarts. */
final class RequestRegistry {
    static final long TTL_MS = 60_000;
    private static final class Entry {
        final SearchRequest request;
        final long created;
        Entry(SearchRequest request, long created) { this.request = request; this.created = created; }
        boolean fresh(long now) { return now >= created && now - created <= TTL_MS; }
    }
    private final Map<String, Entry> results = new HashMap<>();
    private Entry prepared;

    String add(SearchRequest request, long now) {
        if (request == null) return null;
        results.entrySet().removeIf(entry -> !entry.getValue().fresh(now));
        if (results.size() >= 32) results.clear();
        String id = "musicbridge-search:" + UUID.randomUUID();
        results.put(id, new Entry(request, now));
        return id;
    }
    SearchRequest peek(String id, long now) {
        Entry entry = results.get(id);
        return entry != null && entry.fresh(now) ? entry.request : null;
    }
    SearchRequest consume(String id, long now) {
        Entry entry = results.remove(id);
        return entry != null && entry.fresh(now) ? entry.request : null;
    }
    void prepare(SearchRequest request, long now) { prepared = request == null ? null : new Entry(request, now); }
    SearchRequest takePrepared(long now) {
        Entry entry = prepared; prepared = null;
        return entry != null && entry.fresh(now) ? entry.request : null;
    }
    void clearPrepared() { prepared = null; }
}
