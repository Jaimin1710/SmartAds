package AdsClass;

import android.content.Context;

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

import Helpers.AdUtils;
import Helpers.SessionManager;

/**
 * Background WorkManager task refreshing remote ad configuration every {@code workertime} minutes.
 * <p>
 * Important: cold-start / splash must {@link ExistingWorkPolicy#KEEP} so reopening the app does
 * not reset the countdown (that previously prevented the worker from ever firing).
 */
public class AdConfigWorker extends Worker {

    private static final String UNIQUE_WORK_NAME = "smartads_remote_config_sync";
    private static final int DEFAULT_WORKER_MINUTES = 60;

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
        // Next interval from latest workertime (REPLACE only after a run completes)
        scheduleNextSync(appContext, true);
        return parsed != null ? Result.success() : Result.retry();
    }

    /**
     * @param replaceExisting {@code true} after worker finished (schedule next window);
     *                        {@code false} on app/splash start — KEEP existing countdown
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

        Constraints constraints = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();

        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(AdConfigWorker.class)
                .setConstraints(constraints)
                .setInitialDelay(intervalMinutes, TimeUnit.MINUTES)
                .build();

        ExistingWorkPolicy policy = replaceExisting
                ? ExistingWorkPolicy.REPLACE
                : ExistingWorkPolicy.KEEP;

        try {
            WorkManager.getInstance(appContext).enqueueUniqueWork(
                    UNIQUE_WORK_NAME,
                    policy,
                    request
            );
            AdUtils.logD("AdConfigWorker schedule delayMin=" + intervalMinutes
                    + " policy=" + policy);
        } catch (Exception e) {
            AdUtils.logE("Failed to schedule AdConfigWorker", e);
        }
    }
}
