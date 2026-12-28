package com.tarik.dinle;

import android.media.MediaDataSource;

import com.tarik.dinle.core.Gv;
import com.tarik.dinle.core.Yt;

import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * MediaPlayer'a sesi parca parca (512 KB) internetten veren kaynak.
 * Sonraki parcalari onceden ceker; baglantinin suresi dolarsa yeniden cozumler.
 */
final class StreamSource extends MediaDataSource {
    private static final int CHUNK = 512 * 1024;
    private static final int AHEAD = 3;
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);

    private final String videoId;
    private final boolean alt;
    private volatile Yt.Audio audio;
    private final long size;
    private final Object lock = new Object();
    private final Map<Long, byte[]> cache = new LinkedHashMap<Long, byte[]>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, byte[]> eldest) {
            return size() > 24;
        }
    };
    private final Set<Long> loading = new HashSet<>();
    private final Set<java.net.HttpURLConnection> active =
            java.util.Collections.synchronizedSet(new HashSet<>());
    private volatile boolean closed;

    StreamSource(String videoId, Yt.Audio audio, boolean alt) {
        this.videoId = videoId;
        this.alt = alt;
        this.audio = audio;
        this.size = audio.length;
    }

    @Override
    public long getSize() {
        return size;
    }

    @Override
    public int readAt(long position, byte[] buffer, int offset, int len) throws IOException {
        if (position >= size) return -1;
        if (len <= 0) return 0;
        long idx = position / CHUNK;
        byte[] c = chunk(idx);
        for (int i = 1; i <= AHEAD; i++) prefetch(idx + i);
        int inChunk = (int) (position - idx * CHUNK);
        if (inChunk >= c.length) return -1;
        int n = Math.min(len, c.length - inChunk);
        System.arraycopy(c, inChunk, buffer, offset, n);
        return n;
    }

    @Override
    public void close() {
        closed = true;
        synchronized (lock) {
            cache.clear();
            lock.notifyAll();
        }
        // Yarim kalan indirmeleri hemen kes ki kapatma beklemesin
        final java.util.List<java.net.HttpURLConnection> open;
        synchronized (active) {
            open = new java.util.ArrayList<>(active);
            active.clear();
        }
        if (!open.isEmpty()) POOL.execute(() -> {
            for (java.net.HttpURLConnection c : open) {
                try {
                    c.disconnect();
                } catch (Exception ignored) {
                }
            }
        });
    }

    private byte[] chunk(long idx) throws IOException {
        synchronized (lock) {
            while (true) {
                if (closed) throw new IOException("kapandi");
                byte[] c = cache.get(idx);
                if (c != null) return c;
                if (!loading.contains(idx)) {
                    loading.add(idx);
                    break;
                }
                try {
                    lock.wait(500);
                } catch (InterruptedException e) {
                    throw new IOException(e);
                }
            }
        }
        try {
            byte[] data = load(idx);
            synchronized (lock) {
                cache.put(idx, data);
                loading.remove(idx);
                lock.notifyAll();
            }
            return data;
        } catch (IOException e) {
            synchronized (lock) {
                loading.remove(idx);
                lock.notifyAll();
            }
            throw e;
        }
    }

    private void prefetch(long idx) {
        if (idx * CHUNK >= size || closed) return;
        synchronized (lock) {
            if (cache.containsKey(idx) || loading.contains(idx)) return;
            loading.add(idx);
        }
        POOL.execute(() -> {
            try {
                byte[] data = load(idx);
                synchronized (lock) {
                    if (!closed) cache.put(idx, data);
                }
            } catch (IOException ignored) {
            } finally {
                synchronized (lock) {
                    loading.remove(idx);
                    lock.notifyAll();
                }
            }
        });
    }

    private byte[] load(long idx) throws IOException {
        long start = idx * CHUNK;
        int len = (int) Math.min(CHUNK, size - start);
        IOException last = null;
        boolean refreshed = false;
        for (int attempt = 0; attempt < 4; attempt++) {
            if (closed) throw new IOException("kapandi");
            try {
                byte[] d = Gv.fetch(audio.url, start, len, active);
                if (d.length > 0) return d;
                last = new IOException("bos yanit");
            } catch (Gv.ExpiredException e) {
                last = e;
                if (refreshed) break;
                refreshed = true;
                try {
                    Yt.Audio fresh = AudioCache.refresh(videoId, alt);
                    if (fresh.length != size) throw new IOException("bicim degisti");
                    audio = fresh;
                } catch (IOException ex) {
                    throw ex;
                } catch (Exception ex) {
                    throw new IOException(ex);
                }
                continue;
            } catch (IOException e) {
                last = e;
            }
            if (closed) throw new IOException("kapandi");
            try {
                Thread.sleep(600L * (attempt + 1));
            } catch (InterruptedException e) {
                throw new IOException(e);
            }
        }
        throw last != null ? last : new IOException("yuklenemedi");
    }
}
