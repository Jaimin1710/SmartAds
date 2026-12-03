package Models;

import android.os.SystemClock;

/**
 * Wraps a preloaded ad instance with priority metadata and 55-minute expiration check.
 */
public class PreloadedAdWrapper<T> implements Comparable<PreloadedAdWrapper<T>> {
    public static final long AD_EXPIRATION_MS = 55L * 60L * 1000L;

    private final T ad;
    private final String adUnitId;
    private final double ecpm;
    private final int orderIndex;
    private final long loadedElapsedMs;

    public PreloadedAdWrapper(T ad, String adUnitId, double ecpm, int orderIndex) {
        this.ad = ad;
        this.adUnitId = adUnitId;
        this.ecpm = ecpm;
        this.orderIndex = orderIndex;
        this.loadedElapsedMs = SystemClock.elapsedRealtime();
    }

    public T getAd() {
        return ad;
    }

    public String getAdUnitId() {
        return adUnitId;
    }

    public double getEcpm() {
        return ecpm;
    }

    public int getOrderIndex() {
        return orderIndex;
    }

    public long getLoadedElapsedMs() {
        return loadedElapsedMs;
    }

    public boolean isExpired() {
        return (SystemClock.elapsedRealtime() - loadedElapsedMs) >= AD_EXPIRATION_MS;
    }

    @Override
    public int compareTo(PreloadedAdWrapper<T> other) {
        int cmp = Double.compare(other.ecpm, this.ecpm);
        if (cmp != 0) {
            return cmp;
        }
        return Integer.compare(this.orderIndex, other.orderIndex);
    }
}
