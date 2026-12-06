package AdsClass;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Set;

import Helpers.AdUtils;
import Models.AdUnitEcpmItem;
import Models.PreloadedAdWrapper;

/**
 * Shared highest-eCPM-first parallel preloader for Inter / AppOpen / Full-Native pools.
 * Fixed pool size (no server TARGET_READY_ADS / MAX_PARALLEL_LOADS).
 */
public abstract class ParallelAdLoaderBase<T> {

    private static final long CYCLE_FAIL_RETRY_DELAY_MS = 2000L;
    private static final int DEFAULT_TARGET_READY_ADS = 2;
    private static final int DEFAULT_MAX_PARALLEL_LOADS = 3;

    public interface LoadCallback<T> {
        void onLoaded(T ad);
        void onFailed(String reason);
    }

    protected final Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final PriorityQueue<PreloadedAdWrapper<T>> readyQueue = new PriorityQueue<>();
    private final Set<String> inFlightUnits = new HashSet<>();

    private int nextCandidateIndex = 0;
    private boolean hadSuccessInCycle = false;
    private boolean retryScheduled = false;
    private List<AdUnitEcpmItem> currentCycleUnits = new ArrayList<>();

    protected ParallelAdLoaderBase(Context context) {
        this.appContext = context.getApplicationContext();
    }

    protected abstract List<AdUnitEcpmItem> getConfiguredAdUnits();

    protected abstract void loadSingleAd(AdUnitEcpmItem item, LoadCallback<T> callback);

    protected void onAdDiscarded(T ad) {
        // Optional hook for subclasses (e.g., NativeAd.destroy())
    }

    protected int getTargetReadyAds() {
        return DEFAULT_TARGET_READY_ADS;
    }

    protected int getMaxParallelLoads() {
        return DEFAULT_MAX_PARALLEL_LOADS;
    }

    /** Non-expired ready ads already meet target — no new network loads. */
    public synchronized boolean isPoolFull() {
        purgeExpiredAdsLocked();
        return readyQueue.size() >= getTargetReadyAds();
    }

    public synchronized void fillQueue() {
        if (!AdUtils.isNetworkAvailable(appContext)) {
            return;
        }
        purgeExpiredAdsLocked();
        int target = getTargetReadyAds();
        if (readyQueue.size() >= target) {
            return;
        }

        List<AdUnitEcpmItem> configured = getConfiguredAdUnits();
        if (configured == null || configured.isEmpty()) {
            return;
        }
        if (currentCycleUnits.isEmpty() || nextCandidateIndex >= currentCycleUnits.size()) {
            currentCycleUnits = new ArrayList<>(configured);
            nextCandidateIndex = 0;
            hadSuccessInCycle = false;
        }
        dispatchLoadsLocked();
    }

    private synchronized void dispatchLoadsLocked() {
        purgeExpiredAdsLocked();
        int target = getTargetReadyAds();
        int maxParallel = getMaxParallelLoads();

        while (readyQueue.size() + inFlightUnits.size() < Math.max(target, maxParallel)
                && inFlightUnits.size() < maxParallel
                && readyQueue.size() < target
                && nextCandidateIndex < currentCycleUnits.size()) {
            final AdUnitEcpmItem item = currentCycleUnits.get(nextCandidateIndex++);
            final String unitKey = item.getAdUnitId() + "#" + item.getOrderIndex();
            if (inFlightUnits.contains(unitKey)) {
                continue;
            }
            inFlightUnits.add(unitKey);

            mainHandler.post(() -> loadSingleAd(item, new LoadCallback<T>() {
                @Override
                public void onLoaded(T ad) {
                    onUnitLoadFinished(item, unitKey, ad);
                }

                @Override
                public void onFailed(String reason) {
                    onUnitLoadFinished(item, unitKey, null);
                }
            }));
        }

        if (inFlightUnits.isEmpty()
                && readyQueue.size() < target
                && nextCandidateIndex >= currentCycleUnits.size()
                && !hadSuccessInCycle
                && !retryScheduled) {
            scheduleCycleRetryLocked();
        }
    }

    private synchronized void onUnitLoadFinished(AdUnitEcpmItem item, String unitKey, T ad) {
        inFlightUnits.remove(unitKey);
        if (ad != null) {
            hadSuccessInCycle = true;
            readyQueue.add(new PreloadedAdWrapper<>(ad, item.getAdUnitId(), item.getEcpm(), item.getOrderIndex()));
        }
        purgeExpiredAdsLocked();

        if (readyQueue.size() < getTargetReadyAds()) {
            if (nextCandidateIndex < currentCycleUnits.size()) {
                dispatchLoadsLocked();
            } else if (inFlightUnits.isEmpty() && !hadSuccessInCycle && !retryScheduled) {
                scheduleCycleRetryLocked();
            }
        }
    }

    private void scheduleCycleRetryLocked() {
        retryScheduled = true;
        mainHandler.postDelayed(() -> {
            synchronized (ParallelAdLoaderBase.this) {
                retryScheduled = false;
                currentCycleUnits = new ArrayList<>();
                nextCandidateIndex = 0;
                hadSuccessInCycle = false;
            }
            fillQueue();
        }, CYCLE_FAIL_RETRY_DELAY_MS);
    }

    private void purgeExpiredAdsLocked() {
        Iterator<PreloadedAdWrapper<T>> it = readyQueue.iterator();
        while (it.hasNext()) {
            PreloadedAdWrapper<T> wrapper = it.next();
            if (wrapper.isExpired()) {
                it.remove();
                onAdDiscarded(wrapper.getAd());
            }
        }
    }

    public synchronized boolean hasReadyAd() {
        purgeExpiredAdsLocked();
        return !readyQueue.isEmpty();
    }

    public synchronized PreloadedAdWrapper<T> pollBestAd() {
        purgeExpiredAdsLocked();
        PreloadedAdWrapper<T> best = readyQueue.poll();
        if (readyQueue.size() < getTargetReadyAds()) {
            mainHandler.post(this::fillQueue);
        }
        return best;
    }

    public synchronized void clear() {
        while (!readyQueue.isEmpty()) {
            PreloadedAdWrapper<T> item = readyQueue.poll();
            if (item != null) {
                onAdDiscarded(item.getAd());
            }
        }
        inFlightUnits.clear();
        currentCycleUnits.clear();
        nextCandidateIndex = 0;
    }
}
