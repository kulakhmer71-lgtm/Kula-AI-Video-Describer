package com.kula.dubbing;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(32, 40, 32, 32);
        root.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);

        TextView title = new TextView(this);
        title.setText(R.string.home_title);
        title.setTextSize(26);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        if (android.os.Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        root.addView(title);

        TextView intro = new TextView(this);
        intro.setText(R.string.home_intro);
        intro.setTextSize(18);
        intro.setPadding(0, 20, 0, 24);
        root.addView(intro);

        addMode(root, R.string.file_dubbing, R.string.mode_not_ready);
        addMode(root, R.string.web_dubbing, R.string.web_not_ready);
        addMode(root, R.string.live_dubbing, R.string.live_not_ready);

        status = new TextView(this);
        status.setText(R.string.status_scaffold);
        status.setTextSize(16);
        status.setPadding(0, 24, 0, 0);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(status);

        setContentView(root);
    }

    private void addMode(LinearLayout root, int label, int message) {
        Button button = new Button(this);
        button.setText(label);
        button.setContentDescription(getString(label) + ". " + getString(R.string.not_available_yet));
        button.setOnClickListener(v -> status.setText(message));
        root.addView(button);
    }
}
