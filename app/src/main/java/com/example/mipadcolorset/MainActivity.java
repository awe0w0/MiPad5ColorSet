package com.example.mipadcolorset;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int ACCENT = Color.rgb(15, 118, 110);
    private static final int TEXT = Color.rgb(17, 24, 39);
    private static final int MUTED = Color.rgb(100, 116, 139);
    private static final int SURFACE = Color.rgb(246, 247, 248);
    private static final String PREFS_NAME = "display_profile";
    private static final String KEY_HAS_PROFILE = "has_profile";
    private static final String KEY_CONTRAST = "contrast";
    private static final String KEY_SATURATION = "saturation";
    private static final String KEY_LIGHTNESS = "lightness";
    private static final String KEY_HUE = "hue";
    private static final String KEY_GAMMA = "gamma";
    private static final String KEY_GAMUT = "gamut";

    private SliderControl brightness;
    private SliderControl contrast;
    private SliderControl saturation;
    private SliderControl lightness;
    private SliderControl hue;
    private SliderControl gamma;
    private Spinner gamutSpinner;
    private TextView statusView;
    private SampleView sampleView;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        Window window = getWindow();
        window.setStatusBarColor(SURFACE);
        window.setNavigationBarColor(SURFACE);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(28), dp(24), dp(28), dp(28));
        content.setBackgroundColor(SURFACE);

        TextView title = text("MiPad 色彩调节", 26, TEXT, true);
        content.addView(title, lp(-1, -2));

        TextView subtitle = text("成功应用后会保存配置；色彩矩阵需要 Magisk 授权，屏幕亮度优先走系统设置权限。", 14, MUTED, false);
        subtitle.setPadding(0, dp(8), 0, dp(16));
        content.addView(subtitle, lp(-1, -2));

        sampleView = new SampleView(this);
        LinearLayout.LayoutParams sampleParams = lp(-1, dp(86));
        sampleParams.setMargins(0, 0, 0, dp(18));
        content.addView(sampleView, sampleParams);

        boolean wide = getResources().getConfiguration().screenWidthDp >= 700;
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        content.addView(controls, lp(-1, -2));

        LinearLayout left = column();
        LinearLayout right = column();
        controls.addView(left, columnLp(wide, true));
        controls.addView(right, columnLp(wide, false));

        brightness = addSlider(left, "屏幕亮度", 1, 100, readBrightness(), "%d%%");
        contrast = addSlider(left, "对比度", 50, 150, readSavedInt(KEY_CONTRAST, 100, 50, 150), "%d%%");
        saturation = addSlider(left, "饱和度", 0, 200, readSavedInt(KEY_SATURATION, 100, 0, 200), "%d%%");
        lightness = addSlider(right, "色彩明度", 50, 150, readSavedInt(KEY_LIGHTNESS, 100, 50, 150), "%d%%");
        hue = addSlider(right, "色调", -180, 180, readSavedInt(KEY_HUE, 0, -180, 180), "%+d°");
        gamma = addSlider(right, "伽马", 50, 250, readSavedInt(KEY_GAMMA, 100, 50, 250), "%.2f");

        TextView gamutLabel = text("色域", 14, MUTED, false);
        gamutLabel.setPadding(0, dp(10), 0, dp(6));
        right.addView(gamutLabel, lp(-1, -2));

        gamutSpinner = new Spinner(this);
        String[] gamutItems = {"系统管理", "sRGB", "Display P3", "Native"};
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, gamutItems);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        gamutSpinner.setAdapter(adapter);
        gamutSpinner.setSelection(readSavedInt(KEY_GAMUT, 0, 0, 3), false);
        gamutSpinner.setBackgroundColor(Color.WHITE);
        gamutSpinner.setPadding(dp(10), dp(8), dp(10), dp(8));
        right.addView(gamutSpinner, lp(-1, dp(52)));
        gamutSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                updatePreview();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER_VERTICAL);
        buttons.setPadding(0, dp(22), 0, dp(12));
        content.addView(buttons, lp(-1, -2));

        Button apply = button("应用");
        Button reset = button("恢复色彩");
        Button permission = button("亮度权限");
        buttons.addView(apply, weightedButtonLp());
        buttons.addView(reset, weightedButtonLp());
        buttons.addView(permission, weightedButtonLp());

        statusView = text(hasSavedProfile()
                ? "已读取上次成功应用的色彩配置；需要重新下发时点“应用”。"
                : "就绪。非中性颜色参数会在应用时请求 Magisk root。", 13, MUTED, false);
        statusView.setPadding(0, dp(4), 0, 0);
        content.addView(statusView, lp(-1, -2));

        apply.setOnClickListener(v -> applyAll());
        reset.setOnClickListener(v -> resetColor());
        permission.setOnClickListener(v -> openWriteSettings());

        ScrollView scrollView = new ScrollView(this);
        scrollView.addView(content);
        setContentView(scrollView);
        updatePreview();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (brightness != null) {
            brightness.setValue(readBrightness());
        }
    }

    private SliderControl addSlider(LinearLayout parent, String label, int min, int max, int value, String format) {
        SliderControl control = new SliderControl(label, min, max, value, format);
        parent.addView(control.container, lp(-1, -2));
        return control;
    }

    private void applyAll() {
        boolean brightnessOk = applyBrightness();
        if (!needsRootColor()) {
            if (brightnessOk && saveColorProfile()) {
                status("已应用屏幕亮度，并保存中性色彩配置。", true);
            } else if (brightnessOk) {
                status("已应用屏幕亮度，但配置保存失败。", false);
            } else {
                status("屏幕亮度未应用，请授予亮度权限或使用 root。", false);
            }
            return;
        }

        String matrixCommand = buildMatrixCommand();
        String gamutCommand = buildGamutCommand();
        String script = matrixCommand;
        if (!TextUtils.isEmpty(gamutCommand)) {
            script += " && " + gamutCommand;
        }

        RootResult result = runRoot(script);
        if (result.success) {
            boolean saved = saveColorProfile();
            if (brightnessOk && saved) {
                status("已应用并保存色彩配置。", true);
            } else if (saved) {
                status("色彩已应用并保存；屏幕亮度未应用。", false);
            } else {
                status("色彩已应用，但配置保存失败。", false);
            }
        } else {
            status("Root 执行失败：" + result.shortMessage(), false);
        }
    }

    private boolean applyBrightness() {
        int percent = brightness.value();
        int androidValue = Math.max(1, Math.min(255, Math.round(percent * 255f / 100f)));
        float normalized = Math.max(0.01f, Math.min(1f, percent / 100f));
        if (Settings.System.canWrite(this)) {
            try {
                Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, 0);
                Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, androidValue);
                WindowManager.LayoutParams attrs = getWindow().getAttributes();
                attrs.screenBrightness = normalized;
                getWindow().setAttributes(attrs);
                return true;
            } catch (Exception ignored) {
            }
        }

        RootResult result = runRoot(String.format(Locale.US, "cmd display set-brightness %.4f", normalized));
        return result.success;
    }

    private void resetColor() {
        contrast.setValue(100);
        saturation.setValue(100);
        lightness.setValue(100);
        hue.setValue(0);
        gamma.setValue(100);
        gamutSpinner.setSelection(0);
        updatePreview();

        RootResult result = runRoot("service call SurfaceFlinger 1015 i32 0 && service call SurfaceFlinger 1023 i32 0");
        if (result.success) {
            if (saveColorProfile()) {
                status("色彩矩阵已恢复中性，并保存配置。", true);
            } else {
                status("色彩矩阵已恢复中性，但配置保存失败。", false);
            }
        } else {
            status("恢复需要 Magisk root：" + result.shortMessage(), false);
        }
    }

    private void openWriteSettings() {
        Intent intent = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS);
        intent.setData(Uri.parse("package:" + getPackageName()));
        startActivity(intent);
    }

    private boolean needsRootColor() {
        return contrast.value() != 100
                || saturation.value() != 100
                || lightness.value() != 100
                || hue.value() != 0
                || gamma.value() != 100
                || gamutSpinner.getSelectedItemPosition() != 0;
    }

    private String buildMatrixCommand() {
        float contrastValue = contrast.value() / 100f;
        float saturationValue = saturation.value() / 100f;
        float lightnessValue = lightness.value() / 100f;
        float hueValue = hue.value();
        float gammaValue = gamma.value() / 100f;

        float[][] matrix = identity();
        matrix = multiply(contrastMatrix(contrastValue), matrix);
        matrix = multiply(saturationMatrix(saturationValue), matrix);
        matrix = multiply(hueMatrix(hueValue), matrix);
        matrix = multiply(gammaApproxMatrix(gammaValue), matrix);
        matrix = multiply(lightnessMatrix(lightnessValue), matrix);

        StringBuilder builder = new StringBuilder("service call SurfaceFlinger 1015 i32 1");
        float[] values = toColumnMajor(matrix);
        for (float value : values) {
            builder.append(" f ").append(String.format(Locale.US, "%.6f", sanitize(value)));
        }
        return builder.toString();
    }

    private String buildGamutCommand() {
        switch (gamutSpinner.getSelectedItemPosition()) {
            case 1:
                return "service call SurfaceFlinger 1023 i32 0 i32 7";
            case 2:
                return "service call SurfaceFlinger 1023 i32 0 i32 9";
            case 3:
                return "service call SurfaceFlinger 1023 i32 1 i32 0";
            default:
                return "";
        }
    }

    private RootResult runRoot(String command) {
        try {
            Process process = new ProcessBuilder("su", "-c", command).redirectErrorStream(true).start();
            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            StringBuilder output = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                if (output.length() < 900) {
                    output.append(line).append('\n');
                }
            }
            int code = process.waitFor();
            return new RootResult(code == 0, code, output.toString().trim());
        } catch (Exception e) {
            return new RootResult(false, -1, e.getMessage());
        }
    }

    private int readBrightness() {
        try {
            int value = Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS);
            return Math.max(1, Math.min(100, Math.round(value * 100f / 255f)));
        } catch (Exception e) {
            return 50;
        }
    }

    private int readSavedInt(String key, int fallback, int min, int max) {
        int value = prefs == null ? fallback : prefs.getInt(key, fallback);
        return Math.max(min, Math.min(max, value));
    }

    private boolean hasSavedProfile() {
        return prefs != null && prefs.getBoolean(KEY_HAS_PROFILE, false);
    }

    private boolean saveColorProfile() {
        if (prefs == null) {
            return false;
        }
        return prefs.edit()
                .putBoolean(KEY_HAS_PROFILE, true)
                .putInt(KEY_CONTRAST, contrast.value())
                .putInt(KEY_SATURATION, saturation.value())
                .putInt(KEY_LIGHTNESS, lightness.value())
                .putInt(KEY_HUE, hue.value())
                .putInt(KEY_GAMMA, gamma.value())
                .putInt(KEY_GAMUT, gamutSpinner.getSelectedItemPosition())
                .commit();
    }

    private void updatePreview() {
        if (sampleView != null) {
            sampleView.setMatrixPreview(
                    contrast.value() / 100f,
                    saturation.value() / 100f,
                    lightness.value() / 100f,
                    hue.value(),
                    gamma.value() / 100f);
        }
    }

    private void status(String text, boolean ok) {
        statusView.setText(text);
        statusView.setTextColor(ok ? ACCENT : Color.rgb(190, 18, 60));
    }

    private float[][] identity() {
        return new float[][]{
                {1f, 0f, 0f, 0f},
                {0f, 1f, 0f, 0f},
                {0f, 0f, 1f, 0f},
                {0f, 0f, 0f, 1f}
        };
    }

    private float[][] multiply(float[][] a, float[][] b) {
        float[][] out = new float[4][4];
        for (int row = 0; row < 4; row++) {
            for (int col = 0; col < 4; col++) {
                float sum = 0f;
                for (int i = 0; i < 4; i++) {
                    sum += a[row][i] * b[i][col];
                }
                out[row][col] = sum;
            }
        }
        return out;
    }

    private float[][] contrastMatrix(float c) {
        float offset = 0.5f * (1f - c);
        return new float[][]{
                {c, 0f, 0f, offset},
                {0f, c, 0f, offset},
                {0f, 0f, c, offset},
                {0f, 0f, 0f, 1f}
        };
    }

    private float[][] saturationMatrix(float s) {
        float rw = 0.2126f;
        float gw = 0.7152f;
        float bw = 0.0722f;
        float inv = 1f - s;
        return new float[][]{
                {rw * inv + s, gw * inv, bw * inv, 0f},
                {rw * inv, gw * inv + s, bw * inv, 0f},
                {rw * inv, gw * inv, bw * inv + s, 0f},
                {0f, 0f, 0f, 1f}
        };
    }

    private float[][] hueMatrix(float degrees) {
        double rad = Math.toRadians(degrees);
        float cos = (float) Math.cos(rad);
        float sin = (float) Math.sin(rad);
        return new float[][]{
                {0.299f + 0.701f * cos + 0.168f * sin, 0.587f - 0.587f * cos + 0.330f * sin, 0.114f - 0.114f * cos - 0.497f * sin, 0f},
                {0.299f - 0.299f * cos - 0.328f * sin, 0.587f + 0.413f * cos + 0.035f * sin, 0.114f - 0.114f * cos + 0.292f * sin, 0f},
                {0.299f - 0.300f * cos + 1.250f * sin, 0.587f - 0.588f * cos - 1.050f * sin, 0.114f + 0.886f * cos - 0.203f * sin, 0f},
                {0f, 0f, 0f, 1f}
        };
    }

    private float[][] gammaApproxMatrix(float gamma) {
        float safeGamma = Math.max(0.5f, Math.min(2.5f, gamma));
        float scale = (float) (Math.pow(0.5d, 1d / safeGamma) / 0.5d);
        float offset = 0.5f * (1f - scale);
        return new float[][]{
                {scale, 0f, 0f, offset},
                {0f, scale, 0f, offset},
                {0f, 0f, scale, offset},
                {0f, 0f, 0f, 1f}
        };
    }

    private float[][] lightnessMatrix(float lightness) {
        float safeLightness = Math.max(0.5f, Math.min(1.5f, lightness));
        float offset = (safeLightness - 1f) * 0.5f;
        return new float[][]{
                {1f, 0f, 0f, offset},
                {0f, 1f, 0f, offset},
                {0f, 0f, 1f, offset},
                {0f, 0f, 0f, 1f}
        };
    }

    private float[] toColumnMajor(float[][] matrix) {
        float[] values = new float[16];
        int index = 0;
        for (int col = 0; col < 4; col++) {
            for (int row = 0; row < 4; row++) {
                values[index++] = matrix[row][col];
            }
        }
        return values;
    }

    private float sanitize(float value) {
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            return 0f;
        }
        return Math.max(-4f, Math.min(4f, value));
    }

    private TextView text(String value, int sp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setIncludeFontPadding(true);
        if (bold) {
            view.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        }
        return view;
    }

    private Button button(String value) {
        Button button = new Button(this);
        button.setText(value);
        button.setAllCaps(false);
        button.setTextColor(Color.WHITE);
        button.setBackgroundColor(ACCENT);
        return button;
    }

    private LinearLayout.LayoutParams lp(int width, int height) {
        return new LinearLayout.LayoutParams(width == -1 ? ViewGroup.LayoutParams.MATCH_PARENT : width,
                height == -2 ? ViewGroup.LayoutParams.WRAP_CONTENT : height);
    }

    private LinearLayout.LayoutParams weightedButtonLp() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(48), 1f);
        params.setMargins(dp(3), 0, dp(3), 0);
        return params;
    }

    private LinearLayout column() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private LinearLayout.LayoutParams columnLp(boolean wide, boolean leftColumn) {
        if (!wide) {
            return lp(-1, -2);
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        int gap = dp(10);
        params.setMargins(leftColumn ? 0 : gap, 0, leftColumn ? gap : 0, 0);
        return params;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private final class SliderControl {
        final LinearLayout container;
        final TextView valueText;
        final SeekBar seekBar;
        final int min;
        final String format;

        SliderControl(String label, int min, int max, int initial, String format) {
            this.min = min;
            this.format = format;
            container = new LinearLayout(MainActivity.this);
            container.setOrientation(LinearLayout.VERTICAL);
            container.setPadding(0, dp(10), 0, dp(4));

            LinearLayout row = new LinearLayout(MainActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);

            TextView labelView = text(label, 14, MUTED, false);
            valueText = text("", 14, TEXT, true);
            valueText.setGravity(Gravity.RIGHT);
            row.addView(labelView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(valueText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            container.addView(row, lp(-1, -2));

            seekBar = new SeekBar(MainActivity.this);
            seekBar.setMax(max - min);
            container.addView(seekBar, lp(-1, dp(42)));
            setValue(initial);

            seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    updateValueText();
                    updatePreview();
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                }
            });
        }

        int value() {
            return min + seekBar.getProgress();
        }

        void setValue(int value) {
            seekBar.setProgress(Math.max(0, Math.min(seekBar.getMax(), value - min)));
            updateValueText();
        }

        void updateValueText() {
            if ("%.2f".equals(format)) {
                valueText.setText(String.format(Locale.US, format, value() / 100f));
            } else {
                valueText.setText(String.format(Locale.US, format, value()));
            }
        }
    }

    public static final class RootResult {
        final boolean success;
        final int code;
        final String output;

        RootResult(boolean success, int code, String output) {
            this.success = success;
            this.code = code;
            this.output = output == null ? "" : output;
        }

        String shortMessage() {
            if (!TextUtils.isEmpty(output)) {
                return output.length() > 160 ? output.substring(0, 160) : output;
            }
            return "exit " + code;
        }
    }

    public final class SampleView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int[] baseColors = {
                Color.rgb(239, 68, 68),
                Color.rgb(245, 158, 11),
                Color.rgb(16, 185, 129),
                Color.rgb(37, 99, 235),
                Color.rgb(124, 58, 237),
                Color.rgb(15, 23, 42)
        };
        private float c = 1f;
        private float s = 1f;
        private float l = 1f;
        private float h = 0f;
        private float g = 1f;

        SampleView(Activity activity) {
            super(activity);
        }

        void setMatrixPreview(float contrast, float saturation, float lightness, float hue, float gamma) {
            c = contrast;
            s = saturation;
            l = lightness;
            h = hue;
            g = gamma;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float width = getWidth();
            float height = getHeight();
            paint.setColor(Color.WHITE);
            canvas.drawRoundRect(0, 0, width, height, dp(8), dp(8), paint);
            float pad = dp(10);
            float gap = dp(6);
            float swatch = (width - pad * 2 - gap * (baseColors.length - 1)) / baseColors.length;
            for (int i = 0; i < baseColors.length; i++) {
                paint.setColor(transformPreview(baseColors[i]));
                float left = pad + i * (swatch + gap);
                canvas.drawRoundRect(left, pad, left + swatch, height - pad, dp(6), dp(6), paint);
            }
        }

        private int transformPreview(int color) {
            float[] hsv = new float[3];
            Color.colorToHSV(color, hsv);
            hsv[0] = (hsv[0] + h + 360f) % 360f;
            hsv[1] = clamp01(hsv[1] * s);
            int shifted = Color.HSVToColor(hsv);
            float r = Color.red(shifted) / 255f;
            float gr = Color.green(shifted) / 255f;
            float b = Color.blue(shifted) / 255f;
            r = clamp01((r - 0.5f) * c + 0.5f);
            gr = clamp01((gr - 0.5f) * c + 0.5f);
            b = clamp01((b - 0.5f) * c + 0.5f);
            r = (float) Math.pow(r, 1f / Math.max(0.5f, Math.min(2.5f, g)));
            gr = (float) Math.pow(gr, 1f / Math.max(0.5f, Math.min(2.5f, g)));
            b = (float) Math.pow(b, 1f / Math.max(0.5f, Math.min(2.5f, g)));
            float offset = (Math.max(0.5f, Math.min(1.5f, l)) - 1f) * 0.5f;
            r = clamp01(r + offset);
            gr = clamp01(gr + offset);
            b = clamp01(b + offset);
            return Color.rgb(Math.round(r * 255), Math.round(gr * 255), Math.round(b * 255));
        }

        private float clamp01(float value) {
            return Math.max(0f, Math.min(1f, value));
        }
    }
}
