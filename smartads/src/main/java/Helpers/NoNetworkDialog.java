package Helpers;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;

import com.smartads.sdk.R;

/**
 * Offline prompt dialog (dialog_no_network) offering Retry and Exit actions on Splash.
 */
public final class NoNetworkDialog {

    public interface Callback {
        void onRetry();
        void onExit();
    }

    private NoNetworkDialog() {
    }

    public static Dialog show(Activity activity, Callback callback) {
        if (!AdUtils.isActivityValid(activity)) {
            return null;
        }
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_no_network);
        dialog.setCancelable(false);
        dialog.setCanceledOnTouchOutside(false);

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        Button btnRetry = dialog.findViewById(R.id.btn_retry);
        Button btnExit = dialog.findViewById(R.id.btn_exit);

        if (btnRetry != null) {
            btnRetry.setOnClickListener(v -> {
                try {
                    dialog.dismiss();
                } catch (Exception ignored) {
                }
                if (callback != null) {
                    callback.onRetry();
                }
            });
        }
        if (btnExit != null) {
            btnExit.setOnClickListener(v -> {
                try {
                    dialog.dismiss();
                } catch (Exception ignored) {
                }
                if (callback != null) {
                    callback.onExit();
                }
            });
        }

        try {
            dialog.show();
        } catch (Exception e) {
            return null;
        }
        return dialog;
    }
}
