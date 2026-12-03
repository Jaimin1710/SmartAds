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
 * Background WorkManager task refreshing remote ad configuration and rescheduling itself
 * every "workertime" minutes while requiring an active network connection.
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
        JSONObject parsed = ApiClient.fetchServerDataSync(appContext);
        if (parsed != null) {
            AppApplicationClass.initFacebookSdkFromCachedJson(appContext);
            AdUtils.logD("AdConfigWorker refreshed remote config successfully");
        }
        // Always reschedule next run according to latest "workertime" minutes
        scheduleNextSync(appContext, false);
        return parsed != null ? Result.success() : Result.retry();
    }

    public static void scheduleNextSync(Context context, boolean initialTrigger) {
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

        OneTimeWorkRequest.Builder requestBuilder = new OneTimeWorkRequest.Builder(AdConfigWorker.class)
                .setConstraints(constraints)
                .setInitialDelay(intervalMinutes, TimeUnit.MINUTES);

        try {
            WorkManager.getInstance(appContext).enqueueUniqueWork(
                    UNIQUE_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    requestBuilder.build()
            );
        } catch (Exception e) {
            AdUtils.logE("Failed to schedule AdConfigWorker", e);
        }
    }
}
