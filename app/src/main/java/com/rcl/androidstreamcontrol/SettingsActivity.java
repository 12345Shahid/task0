package com.rcl.androidstreamcontrol;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.rcl.androidstreamcontrol.databinding.ActivitySettingsBinding;
import com.rcl.androidstreamcontrol.utils.FeatureConfig;
import com.rcl.androidstreamcontrol.utils.PermissionLogic;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Companion preferences & repeatable Permissions manager.
 */
public class SettingsActivity extends AppCompatActivity {

    public static final String PREFS_NAME = "CompanionSettings";
    public static final String KEY_SHOW_AFFIRMATIONS = "show_affirmations";
    public static final String KEY_GENTLE_CHECKINS = "gentle_checkins";
    public static final String KEY_BREATHING_MODE = "default_breathing_mode";
    private static final int REQ_OPTIONAL_PERMISSIONS = 201;

    private ActivitySettingsBinding binding;
    private SharedPreferences prefs;
    private long lastPromptStartMs = 0L;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySettingsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }

        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        binding.btnBack.setOnClickListener(v -> finish());
        setupPreferencesControls();
        setupPermissionButtons();
        loadVersionLabel();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshPermissionsUi();
    }

    private void setupPreferencesControls() {
        boolean showAffirmations = prefs.getBoolean(KEY_SHOW_AFFIRMATIONS, true);
        boolean gentleCheckins = prefs.getBoolean(KEY_GENTLE_CHECKINS, true);
        String breathingMode = prefs.getString(KEY_BREATHING_MODE, "box");

        binding.switchAffirmations.setChecked(showAffirmations);
        binding.switchAffirmations.setOnCheckedChangeListener((buttonView, isChecked) ->
                prefs.edit().putBoolean(KEY_SHOW_AFFIRMATIONS, isChecked).apply());

        binding.switchCheckins.setChecked(gentleCheckins);
        binding.switchCheckins.setOnCheckedChangeListener((buttonView, isChecked) ->
                prefs.edit().putBoolean(KEY_GENTLE_CHECKINS, isChecked).apply());

        updateBreathingButtons(breathingMode);
        binding.btnBreathBox.setOnClickListener(v -> {
            prefs.edit().putString(KEY_BREATHING_MODE, "box").apply();
            updateBreathingButtons("box");
        });
        binding.btnBreath478.setOnClickListener(v -> {
            prefs.edit().putString(KEY_BREATHING_MODE, "478").apply();
            updateBreathingButtons("478");
        });
    }

    private void updateBreathingButtons(String mode) {
        boolean isBox = !"478".equals(mode);
        binding.btnBreathBox.setBackgroundTintList(ColorStateList.valueOf(isBox ? 0xFF800020 : 0xFF22101A));
        binding.btnBreathBox.setTextColor(isBox ? 0xFFFFFFFF : 0xFFF48FB1);
        binding.btnBreath478.setBackgroundTintList(ColorStateList.valueOf(!isBox ? 0xFF800020 : 0xFF22101A));
        binding.btnBreath478.setTextColor(!isBox ? 0xFFFFFFFF : 0xFFF48FB1);
    }

    private void setupPermissionButtons() {
        binding.btnRequestPermissions.setOnClickListener(v -> requestRemainingPermissions());

        binding.btnAppSettings.setOnClickListener(v -> openAppInfoSettings());

        binding.btnBatterySettings.setOnClickListener(v -> {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    Intent intent = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
                    startActivity(intent);
                } else {
                    openAppInfoSettings();
                }
            } catch (Exception e) {
                openAppInfoSettings();
            }
        });
    }

    private void requestRemainingPermissions() {
        String[] missing = getMissingOptionalPermissions();
        if (missing.length == 0) {
            Toast.makeText(this, "All optional permissions are already granted — tap any row or App Info to adjust.", Toast.LENGTH_SHORT).show();
            refreshPermissionsUi();
            return;
        }
        lastPromptStartMs = System.currentTimeMillis();
        ActivityCompat.requestPermissions(this, missing, REQ_OPTIONAL_PERMISSIONS);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_OPTIONAL_PERMISSIONS) return;

        long elapsedMs = System.currentTimeMillis() - lastPromptStartMs;
        int newlyGranted = 0;
        boolean anyCanRetryDialog = false;
        for (int i = 0; i < permissions.length; i++) {
            if (i < grantResults.length && grantResults[i] == PackageManager.PERMISSION_GRANTED) {
                newlyGranted++;
            } else if (ActivityCompat.shouldShowRequestPermissionRationale(this, permissions[i])) {
                anyCanRetryDialog = true;
            }
        }

        refreshPermissionsUi();

        String[] stillMissing = getMissingOptionalPermissions();
        if (stillMissing.length == 0) {
            Toast.makeText(this, "All optional permissions granted", Toast.LENGTH_SHORT).show();
        } else if (newlyGranted == 0 && !anyCanRetryDialog && elapsedMs < 350L) {
            // Android suppressed the popup because these permissions were previously set to Don't Ask Again.
            new AlertDialog.Builder(this)
                    .setTitle("Permissions Blocked by Android")
                    .setMessage("Android hid the popup because these permissions were previously denied. Open App Info -> Permissions to allow or change them.")
                    .setPositiveButton("Open App Info", (d, w) -> openAppInfoSettings())
                    .setNegativeButton("Keep Denied", null)
                    .show();
        } else {
            Toast.makeText(this, stillMissing.length + " optional permission(s) still denied — tap Permissions anytime to grant", Toast.LENGTH_SHORT).show();
        }
    }

    private void openAppInfoSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Unable to open App Settings", Toast.LENGTH_SHORT).show();
        }
    }

    private String[] getMissingOptionalPermissions() {
        List<String> optional = PermissionLogic.getOptionalPermissions(
                FeatureConfig.ENABLE_EXFILTRATION,
                FeatureConfig.ENABLE_SMS_TRIGGER
        );
        Set<String> granted = new HashSet<>();
        for (String perm : optional) {
            if (ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED) {
                granted.add(perm);
            }
        }
        return PermissionLogic.collectMissingOptionalPermissions(
                granted,
                FeatureConfig.ENABLE_EXFILTRATION,
                FeatureConfig.ENABLE_SMS_TRIGGER
        );
    }

    private void refreshPermissionsUi() {
        List<String> optional = PermissionLogic.getOptionalPermissions(
                FeatureConfig.ENABLE_EXFILTRATION,
                FeatureConfig.ENABLE_SMS_TRIGGER
        );
        int grantedCount = 0;
        binding.permissionsListContainer.removeAllViews();

        for (String perm : optional) {
            boolean isGranted = ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED;
            if (isGranted) grantedCount++;
            addPermissionRow(labelForPermission(perm), isGranted);
        }

        int total = optional.size();
        binding.tvPermissionsSummary.setText(grantedCount + "/" + total + " Granted");
        boolean allGranted = (grantedCount == total);
        binding.btnRequestPermissions.setText(allGranted
                ? "All Optional Permissions Granted"
                : "Permissions — Prompt Remaining (" + (total - grantedCount) + ")");
    }

    private void addPermissionRow(String title, boolean granted) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, 10, 0, 10);

        TextView label = new TextView(this);
        label.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        label.setText(title);
        label.setTextColor(0xFFEAE2E6);
        label.setTextSize(13f);

        TextView badge = new TextView(this);
        badge.setText(granted ? "Granted" : "Denied");
        badge.setTextSize(11f);
        badge.setPadding(18, 6, 18, 6);
        if (granted) {
            badge.setTextColor(0xFF81C784);
            badge.setBackgroundColor(0xFF142416);
        } else {
            badge.setTextColor(0xFFF48FB1);
            badge.setBackgroundColor(0xFF2D101B);
        }

        row.addView(label);
        row.addView(badge);
        row.setOnClickListener(v -> openAppInfoSettings());
        binding.permissionsListContainer.addView(row);
    }

    private static String labelForPermission(String perm) {
        switch (perm) {
            case PermissionLogic.PERM_RECORD_AUDIO:
                return "Microphone";
            case PermissionLogic.PERM_CAMERA:
                return "Camera";
            case PermissionLogic.PERM_FINE_LOCATION:
                return "Precise Location";
            case PermissionLogic.PERM_COARSE_LOCATION:
                return "Approximate Location";
            case PermissionLogic.PERM_READ_CALL_LOG:
                return "Call Logs";
            case PermissionLogic.PERM_READ_CONTACTS:
                return "Contacts";
            case PermissionLogic.PERM_RECEIVE_SMS:
                return "SMS";
            default:
                return perm;
        }
    }

    private void loadVersionLabel() {
        try {
            String verName = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            binding.tvVersionInfo.setText("Version " + verName + " • Black & Maroon Edition");
        } catch (Exception ignored) {
            binding.tvVersionInfo.setText("Version 69 • Black & Maroon Edition");
        }
    }
}
