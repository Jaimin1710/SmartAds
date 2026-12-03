package Helpers;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;

import com.smartads.sdk.R;

/**
 * Full-screen translucent progress overlay displayed during ad loading ("Ad Loading...").
 */
public class FullScreenLoadingDialog extends Dialog {

    private final String message;

    public FullScreenLoadingDialog(Activity activity) {
        this(activity, activity.getString(R.string.sa_ad_loading));
    }

    public FullScreenLoadingDialog(Activity activity, String message) {
        super(activity, R.style.Theme_SmartAds_LoadingDialog);
        this.message = (message == null || message.trim().isEmpty())
                ? activity.getString(R.string.sa_ad_loading)
                : message;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.dialog_fullscreen_loading);
        setCancelable(false);
        setCanceledOnTouchOutside(false);

        Window window = getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT);
        }

        TextView tvMessage = findViewById(R.id.tv_loading_message);
        if (tvMessage != null) {
            tvMessage.setText(message);
        }
    }

    public static FullScreenLoadingDialog showSafe(Activity activity, String message) {
        if (!AdUtils.isActivityValid(activity)) {
            return null;
        }
        try {
            FullScreenLoadingDialog dialog = new FullScreenLoadingDialog(activity, message);
            dialog.show();
            return dialog;
        } catch (Exception e) {
            return null;
        }
    }

    public static void dismissSafe(FullScreenLoadingDialog dialog, Activity activity) {
        if (dialog == null) {
            return;
        }
        try {
            if (dialog.isShowing() && AdUtils.isActivityValid(activity)) {
                dialog.dismiss();
            }
        } catch (Exception ignored) {
        }
    }
}
