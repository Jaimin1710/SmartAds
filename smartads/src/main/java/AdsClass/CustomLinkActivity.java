package AdsClass;

import android.os.Bundle;
import android.text.TextUtils;
import android.webkit.WebView;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.smartads.sdk.R;

import Helpers.SessionManager;

/**
 * Activity rendering custom affiliate / sponsor URLs (priority code 8).
 */
public class CustomLinkActivity extends AppCompatActivity {

    public static final String EXTRA_URL = "extra_custom_link_url";
    private WebView webView;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_custom_link);

        String url = getIntent().getStringExtra(EXTRA_URL);
        if (TextUtils.isEmpty(url)) {
            url = SessionManager.getString(this, SessionManager.KEY_AFFILIATE_AD_LINK, "");
        }
        if (TextUtils.isEmpty(url)) {
            url = QurekaAdManager.getNextQurekaUrl(this);
        }

        webView = findViewById(R.id.web_view_custom_link);
        ProgressBar progressBar = findViewById(R.id.pb_custom_link_loading);
        TextView tvTitle = findViewById(R.id.tv_custom_link_title);
        ImageView ivClose = findViewById(R.id.iv_custom_link_close);

        WebQurekaActivity.configureAdWebView(this, webView, progressBar, tvTitle, ivClose, url);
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
