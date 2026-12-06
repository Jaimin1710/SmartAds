package AdsClass;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import org.json.JSONObject;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import Helpers.AdUtils;
import Helpers.SessionManager;

/**
 * Refreshes remote ad config every {@code workertime} minutes.
 * <p>
 * WorkManager alone is inexact (1‑min delay often waits many minutes). So we:
 * <ul>
 *   <li>Persist {@link SessionManager#KEY_WORKER_NEXT_AT} — countdown survives reopen</li>
 *   <li>Arm an in‑process {@link Handler} for on‑time fire while the app process lives</li>
 *   <li>Keep WorkManager as backup if the process dies</li>
 *   <li>Cold start / splash uses KEEP (remaining time) — full reset only after a run</li>
 * </ul>
 */
public class AdConfigWorker extends Worker {

    private static final String UNIQUE_WORK_NAME = "smartads_remote_config_sync";
    private static final int DEFAULT_WORKER_MINUTES = 60;

    private static final Handler HANDLER = new Handler(Looper.getMainLooper());
    private static final AtomicBoolean HANDLER_ARMED = new AtomicBoolean(false);
    private static Runnable pendingTick;

    public AdConfigWorker(@NonNull Context context, @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context appContext = getApplicationContext();
        AdUtils.logD("AdConfigWorker running — fetching remote config");
        JSONObject parsed = ApiClient.fetchServerDataSync(appContext);
        if (parsed != null) {
            AppApplicationClass.initFacebookSdkFromCachedJson(appContext);
            String ver = SessionManager.getString(appContext, SessionManager.KEY_VERSION, "");
            AdUtils.logD("AdConfigWorker OK — version=" + ver);
        } else {
            AdUtils.logD("AdConfigWorker fetch/parse failed — will retry");
        }
        // Next interval from latest workertime (full reset only after a run)
        scheduleNextSync(appContext, true);
        return parsed != null ? Result.success() : Result.retry();
    }

    /**
     * @param replaceExisting {@code true} after worker finished (new full interval);
     *                        {@code false} on app/splash — keep remaining countdown
     */
    public static void scheduleNextSync(Context context, boolean replaceExisting) {
        if (context == null) {
            return;
        }
        Context appContext = context.getApplicationContext();
        int intervalMinutes = SessionManager.getInt(appContext, SessionManager.KEY_WORKER_TIME, DEFAULT_WORKER_MINUTES);
        if (intervalMinutes <= 0) {
            intervalMinutes = DEFAULT_WORKER_MINUTES;
        }
        long intervalMs = TimeUnit.MINUTES.toMillis(intervalMinutes);
        long now = System.currentTimeMillis();
        long nextAt = SessionManager.getLong(appContext, SessionManager.KEY_WORKER_NEXT_AT, 0L);

        long delayMs;
        ExistingWorkPolicy policy;

        if (!replaceExisting && nextAt > now) {
            // Countdown already running — keep remaining, but never longer than current workertime
            // (default 60 was often scheduled before splash API set workertime=1)
            delayMs = nextAt - now;
            if (delayMs > intervalMs) {
                delayMs = intervalMs;
                nextAt = now + intervalMs;
                SessionManager.putLong(appContext, SessionManager.KEY_WORKER_NEXT_AT, nextAt);
                policy = ExistingWorkPolicy.REPLACE;
                AdUtils.logD("AdConfigWorker CLAMP delayMin=" + intervalMinutes
                        + " nextAt=" + nextAt);
            } else {
                policy = ExistingWorkPolicy.KEEP;
                AdUtils.logD("AdConfigWorker KEEP remainingSec=" + (delayMs / 1000)
                        + " nextAt=" + nextAt);
            }
        } else if (!replaceExisting && nextAt > 0L && nextAt <= now) {
            // Due while WM was late — fire ASAP, then doWork will schedule the next full window
            delayMs = 0L;
            policy = ExistingWorkPolicy.REPLACE;
            SessionManager.putLong(appContext, SessionManager.KEY_WORKER_NEXT_AT, now);
            AdUtils.logD("AdConfigWorker OVERDUE — enqueue immediate");
        } else {
            // Fresh schedule or post-run reset
            delayMs = intervalMs;
            nextAt = now + intervalMs;
            SessionManager.putLong(appContext, SessionManager.KEY_WORKER_NEXT_AT, nextAt);
            policy = replaceExisting ? ExistingWorkPolicy.REPLACE : ExistingWorkPolicy.KEEP;
            AdUtils.logD("AdConfigWorker schedule delayMin=" + intervalMinutes
                    + " policy=" + policy + " nextAt=" + nextAt);
        }

        if (delayMs <= 0L) {
            cancelInProcess();
            enqueueWorkManager(appContext, 0L, ExistingWorkPolicy.REPLACE);
            return;
        }
        armInProcess(appContext, delayMs);
        enqueueWorkManager(appContext, delayMs, policy);
    }

    private static void cancelInProcess() {
        if (pendingTick != null) {
            HANDLER.removeCallbacks(pendingTick);
            pendingTick = null;
        }
        HANDLER_ARMED.set(false);
    }

    /** Reliable while process alive — WorkManager alone misses short delays. */
    private static void armInProcess(Context appContext, long delayMs) {
        final Context ctx = appContext.getApplicationContext();
        cancelInProcess();
        pendingTick = () -> {
            HANDLER_ARMED.set(false);
            pendingTick = null;
            AdUtils.logD("AdConfigWorker Handler tick — enqueue now");
            enqueueWorkManager(ctx, 0L, ExistingWorkPolicy.REPLACE);
        };
        HANDLER_ARMED.set(true);
        HANDLER.postDelayed(pendingTick, delayMs);
    }

    private static void enqueueWorkManager(Context appContext, long delayMs, ExistingWorkPolicy policy) {
        Constraints constraints = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();

        OneTimeWorkRequest.Builder builder = new OneTimeWorkRequest.Builder(AdConfigWorker.class)
                .setConstraints(constraints);
        if (delayMs > 0L) {
            builder.setInitialDelay(delayMs, TimeUnit.MILLISECONDS);
        }

        try {
            WorkManager.getInstance(appContext).enqueueUniqueWork(
                    UNIQUE_WORK_NAME,
                    policy,
                    builder.build()
            );
        } catch (Exception e) {
            AdUtils.logE("Failed to schedule AdConfigWorker", e);
        }
    }
}
