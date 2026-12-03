package AdsClass;

import android.annotation.SuppressLint;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.smartads.sdk.R;

/**
 * In-app WebView Activity for Qureka ad placements (priority code 5).
 */
public class WebQurekaActivity extends AppCompatActivity {

    public static final String EXTRA_URL = "extra_ad_url";
    private WebView webView;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_web_qureka);

        String url = getIntent().getStringExtra(EXTRA_URL);
        if (TextUtils.isEmpty(url)) {
            url = QurekaAdManager.getNextQurekaUrl(this);
        }

        webView = findViewById(R.id.web_view_qureka);
        ProgressBar progressBar = findViewById(R.id.pb_web_loading);
        TextView tvTitle = findViewById(R.id.tv_web_title);
        ImageView ivClose = findViewById(R.id.iv_web_close);

        configureAdWebView(this, webView, progressBar, tvTitle, ivClose, url);
    }

    @SuppressLint("SetJavaScriptEnabled")
    static void configureAdWebView(
            AppCompatActivity activity,
            WebView webView,
            ProgressBar progressBar,
            TextView tvTitle,
            ImageView ivClose,
            String targetUrl
    ) {
        AppOpenManager.setAdCurrentlyShowing(true);
        if (ivClose != null) {
            ivClose.setOnClickListener(v -> finishWebActivity(activity));
        }
        activity.getOnBackPressedDispatcher().addCallback(activity, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (webView != null && webView.canGoBack()) {
                    webView.goBack();
                } else {
                    finishWebActivity(activity);
                }
            }
        });

        if (webView == null || !isSafeHttpUrl(targetUrl)) {
            finishWebActivity(activity);
            return;
        }

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (progressBar != null) {
                    progressBar.setProgress(newProgress);
                    progressBar.setVisibility(newProgress >= 100 ? View.GONE : View.VISIBLE);
                }
            }

            @Override
            public void onReceivedTitle(WebView view, String title) {
                if (tvTitle != null && !TextUtils.isEmpty(title)) {
                    tvTitle.setText(title);
                }
            }
        });

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                if (progressBar != null) {
                    progressBar.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String url = request != null && request.getUrl() != null ? request.getUrl().toString() : "";
                return !isSafeHttpUrl(url);
            }
        });

        webView.loadUrl(targetUrl);
    }

    static boolean isSafeHttpUrl(String url) {
        if (TextUtils.isEmpty(url)) {
            return false;
        }
        String lower = url.trim().toLowerCase();
        return lower.startsWith("https://") || lower.startsWith("http://");
    }

    private static void finishWebActivity(AppCompatActivity activity) {
        AppOpenManager.setAdCurrentlyShowing(false);
        activity.finish();
        QurekaAdManager.onActivityResume();
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        AppOpenManager.setAdCurrentlyShowing(false);
        super.onDestroy();
    }
}
