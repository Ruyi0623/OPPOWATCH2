package com.zcode.deepchat;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.io.File;

/**
 * 语音输入页：录音 → 静音自动断句 → DeepSeek ASR → 回传文字。
 * 372×430 专属布局：声波环 + 底部两个大按钮。
 */
public class VoiceActivity extends ThemedActivity implements VoiceRecorder.Listener {
    private static final int REQ_MIC = 7;

    private static final int ST_RECORDING = 0;
    private static final int ST_RECOGNIZING = 1;
    private static final int ST_ERROR = 2;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final VoiceRecorder recorder = new VoiceRecorder();
    private final DeepSeekClient client = new DeepSeekClient();

    private SonarView sonar;
    private ImageView micIcon;
    private ProgressBar spinner;
    private TextView timer;
    private TextView status;
    private TextView cancelBtn;
    private TextView actionBtn;
    private View buttonSpacer;
    private File wav;

    private int state = ST_RECORDING;
    private boolean finished;
    private boolean canRetryUpload;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        wav = new File(getCacheDir(), "voice_in.wav");
        buildUi();

        if (!Settings.hasKey(this)) {
            Ui.toast(this, getString(R.string.err_no_key));
            finish();
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
        } else {
            begin();
        }
    }
    private void buildUi() {
        int surface = Ui.color(this, R.color.md_surface);
        int onSurface = Ui.color(this, R.color.md_on_surface);
        int variant = Ui.color(this, R.color.md_on_surface_variant);
        int sonarColor = Ui.color(this, R.color.md_sonar);
        int primary = Ui.color(this, R.color.md_primary);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(surface);

        LinearLayout page = Ui.column(this);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 8));
        root.addView(page, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout titleRow = Ui.row(this);
        titleRow.setGravity(Gravity.CENTER);
        View dot = Ui.dot(this, sonarColor, 4);
        Ui.margins(dot, 0, 0, 6, 0);
        titleRow.addView(dot);
        TextView title = Ui.text(this, getString(R.string.voice_listening), 12, onSurface, true);
        titleRow.addView(title);
        page.addView(titleRow);

        TextView hint = Ui.text(this, getString(R.string.voice_hint), 9, variant, false);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hlp = Ui.lp(this, -1, -2);
        hlp.topMargin = Ui.dp(this, 1);
        page.addView(hint, hlp);

        FrameLayout sonarBox = new FrameLayout(this);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(-1, 0, 1f);
        wlp.topMargin = Ui.dp(this, 2);
        page.addView(sonarBox, wlp);

        sonar = new SonarView(this);
        sonarBox.addView(sonar, new FrameLayout.LayoutParams(-1, -1));

        micIcon = new ImageView(this);
        micIcon.setImageResource(R.drawable.ic_mic);
        micIcon.setColorFilter(sonarColor);
        FrameLayout.LayoutParams mlp = new FrameLayout.LayoutParams(
                Ui.dp(this, 26), Ui.dp(this, 26), Gravity.CENTER);
        sonarBox.addView(micIcon, mlp);
        micIcon.setTranslationY(-Ui.dp(this, 4));

        timer = Ui.text(this, "0:00", 10, variant, true);
        timer.setGravity(Gravity.CENTER);
        timer.setTypeface(Typeface.MONOSPACE);
        timer.setLetterSpacing(0.06f);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER);
        sonarBox.addView(timer, tlp);
        timer.setTranslationY(Ui.dp(this, 32));

        spinner = Ui.spinner(this);
        spinner.setIndeterminateTintList(ColorStateList.valueOf(sonarColor));
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(
                Ui.dp(this, 26), Ui.dp(this, 26), Gravity.CENTER);
        sonarBox.addView(spinner, slp);
        spinner.setVisibility(View.GONE);

        status = Ui.text(this, "", 9.5f, variant, false);
        status.setGravity(Gravity.CENTER);
        status.setMinHeight(Ui.dp(this, 16));
        page.addView(status);

        LinearLayout buttons = Ui.row(this);
        LinearLayout.LayoutParams blp = Ui.lp(this, -1, 38);
        blp.topMargin = Ui.dp(this, 4);
        page.addView(buttons, blp);

        cancelBtn = Ui.link(this, getString(R.string.voice_cancel), variant, 10.5f);
        cancelBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (state == ST_ERROR && canRetryUpload) {
                    begin();
                } else {
                    cancelAll();
                }
            }
        });
        buttons.addView(cancelBtn);

        View spacer = new View(this);
        buttonSpacer = spacer;
        buttons.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        actionBtn = Ui.text(this, getString(R.string.voice_finish), 11,
                Ui.color(this, R.color.md_on_primary), true);
        actionBtn.setGravity(Gravity.CENTER);
        actionBtn.setMinHeight(Ui.dp(this, 34));
        actionBtn.setPadding(Ui.dp(this, 20), Ui.dp(this, 8),
                Ui.dp(this, 20), Ui.dp(this, 8));
        actionBtn.setBackground(Ui.ripple(this, Ui.round(this, primary, 17)));
        actionBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onAction();
            }
        });
        buttons.addView(actionBtn);

        setContentView(root);
    }

    private void begin() {
        state = ST_RECORDING;
        finished = false;
        canRetryUpload = false;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            return;
        }
        ui.post(new Runnable() {
            @Override
            public void run() {
                status.setTextColor(Ui.color(VoiceActivity.this,
                        R.color.md_on_surface_variant));
                status.setText("");
                timer.setText("0:00");
                micIcon.setVisibility(View.VISIBLE);
                spinner.setVisibility(View.GONE);
                setActionsVisible(true);
                actionBtn.setText(getString(R.string.voice_finish));
                cancelBtn.setText(getString(R.string.voice_cancel));
                sonar.reset();
                sonar.setActive(true);
            }
        });
        boolean ok = recorder.start(wav, this);
        if (!ok) {
            ui.post(new Runnable() {
                @Override
                public void run() {
                    showError(getString(R.string.voice_failed), false);
                }
            });
            return;
        }
        haptic(12);
        ui.postDelayed(tick, 200);
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (state != ST_RECORDING) return;
            timer.setText(format(recorder.durationMs()));
            ui.postDelayed(this, 200);
        }
    };

    private void onAction() {
        if (state == ST_ERROR) {
            if (canRetryUpload) {
                recognize();
            } else {
                begin();
            }
            return;
        }
        if (state != ST_RECORDING) return;
        finishRecording();
    }

    private void finishRecording() {
        ui.removeCallbacks(tick);
        recorder.stop();
        sonar.reset();
        long ms = recorder.durationMs();
        if (ms < 400) {
            showError(getString(R.string.voice_too_short), false);
            return;
        }
        haptic(18);
        recognize();
    }

    @Override
    public void onLevel(float level) {
        if (state == ST_RECORDING) sonar.pushLevel(level);
    }

    @Override
    public void onAutoStop(boolean hadSpeech) {
        if (state != ST_RECORDING) return;
        ui.removeCallbacks(tick);
        recorder.stop();
        if (!hadSpeech) {
            showError(getString(R.string.voice_no_speech), false);
            return;
        }
        if (recorder.durationMs() < 400) {
            showError(getString(R.string.voice_too_short), false);
            return;
        }
        haptic(18);
        recognize();
    }

    private void recognize() {
        state = ST_RECOGNIZING;
        status.setTextColor(Ui.color(this, R.color.md_on_surface_variant));
        status.setText(getString(R.string.voice_recognizing));
        micIcon.setVisibility(View.GONE);
        spinner.setVisibility(View.VISIBLE);
        setActionsVisible(false);
        timer.setText(format(recorder.durationMs()));
        if (sonar != null) sonar.setActive(false);

        final String key = Settings.apiKey(this);
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final String text = client.transcribe(key, wav);
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            if (finished) return;
                            if (text == null || text.trim().isEmpty()) {
                                showError(getString(R.string.err_empty_text), false);
                                return;
                            }
                            Intent data = new Intent();
                            data.putExtra("text", text.trim());
                            setResult(Activity.RESULT_OK, data);
                            finished = true;
                            finish();
                        }
                    });
                } catch (final DeepSeekClient.ApiException e) {
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            showError(errorText(e.messageRes, e.detail), true);
                        }
                    });
                } catch (final Exception e) {
                    android.util.Log.w("DeepChat", "asr failed", e);
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            showError(errorText(R.string.err_asr,
                                    String.valueOf(e.getMessage())), true);
                        }
                    });
                }
            }
        }, "asr").start();
    }

    private String errorText(int res, String detail) {
        String d = detail == null ? "" : detail;
        if (res == R.string.err_generic || res == R.string.err_asr) {
            return getString(res, d);
        }
        return getString(res);
    }

    private void showError(String message, boolean retryUpload) {
        state = ST_ERROR;
        canRetryUpload = retryUpload;
        ui.removeCallbacks(tick);
        status.setTextColor(Ui.color(this, R.color.md_error));
        status.setText(message);
        spinner.setVisibility(View.GONE);
        micIcon.setVisibility(View.VISIBLE);
        setActionsVisible(true);
        if (sonar != null) sonar.setActive(false);
        if (retryUpload) {
            actionBtn.setText(getString(R.string.voice_retry));
            cancelBtn.setText(getString(R.string.voice_rerecord));
        } else {
            actionBtn.setText(getString(R.string.voice_rerecord));
            cancelBtn.setText(getString(R.string.voice_cancel));
        }
    }

    private void setActionsVisible(boolean visible) {
        if (actionBtn == null) return;
        actionBtn.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (buttonSpacer != null) {
            buttonSpacer.setVisibility(visible ? View.VISIBLE : View.GONE);
        }
        LinearLayout.LayoutParams lp;
        if (visible) {
            lp = new LinearLayout.LayoutParams(-2, -1);
            cancelBtn.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        } else {
            lp = new LinearLayout.LayoutParams(0, -1, 1f);
            cancelBtn.setGravity(Gravity.CENTER);
        }
        cancelBtn.setLayoutParams(lp);
    }

    private void cancelAll() {
        finished = true;
        ui.removeCallbacks(tick);
        recorder.cancel();
        client.cancel();
        setResult(Activity.RESULT_CANCELED);
        finish();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        if (requestCode != REQ_MIC) return;
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            begin();
        } else {
            showError(getString(R.string.voice_denied), false);
        }
    }

    @Override
    public void onBackPressed() {
        cancelAll();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        finished = true;
        ui.removeCallbacks(tick);
        recorder.stop();
        client.cancel();
    }

    private static String format(long ms) {
        long sec = ms / 1000;
        return String.format(java.util.Locale.US, "%d:%02d", sec / 60, sec % 60);
    }
}
