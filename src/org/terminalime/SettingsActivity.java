package org.terminalime;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

public class SettingsActivity extends Activity {

    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("terminal_ime_prefs", MODE_PRIVATE);

        // ScrollView для прокрутки настроек
        android.widget.ScrollView scrollView = new android.widget.ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setVerticalScrollBarEnabled(true);
        scrollView.setBackgroundColor(Color.parseColor("#1e1e2e"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#1e1e2e"));
        root.setPadding(40, 60, 40, 60);

        addTitle(root, "TerminalIME Settings");
        addDivider(root);

        addSlider(root, "Key height (px)", "key_height", 80, 200, prefs.getInt("key_height", 130));
        addSlider(root, "Font size (sp)", "font_size", 12, 30, prefs.getInt("font_size", 18));
        addSlider(root, "Gap Horizontal (px)", "gap_size_h", 0, 15, prefs.getInt("gap_size_h", 4));
        addSlider(root, "Gap Vertical (px)", "gap_size_v", 0, 15, prefs.getInt("gap_size_v", 4));
        addSlider(root, "Corner radius (px)", "corner_radius", 0, 40, prefs.getInt("corner_radius", 12));
        addSlider(root, "Vibrate duration (ms)", "vibrate_duration", 10, 100, prefs.getInt("vibrate_duration", 20));
        addSlider(root, "Clipboard history size", "clipboard_history_size", 5, 50, prefs.getInt("clipboard_history_size", 20));

        addDivider(root);

        // === ВЫБОР JSON РАСКЛАДКИ ===
        TextView jsonTitle = new TextView(this);
        jsonTitle.setText("Custom Layout (JSON File)");
        jsonTitle.setTextColor(Color.parseColor("#89b4fa"));
        jsonTitle.setTextSize(18);
        jsonTitle.setPadding(0, 20, 0, 10);
        root.addView(jsonTitle);

        Button pickJsonBtn = new Button(this);
        pickJsonBtn.setText("📂 Выбрать файл раскладки (JSON)");
        pickJsonBtn.setBackgroundColor(Color.parseColor("#45475a"));
        pickJsonBtn.setTextColor(Color.parseColor("#cdd6f4"));
        pickJsonBtn.setTextSize(16);
        pickJsonBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("application/json");
                i.addCategory(Intent.CATEGORY_OPENABLE);
                try { startActivityForResult(i, 1001); }
                catch (Exception e) { Toast.makeText(SettingsActivity.this, "Нет файлового менеджера", Toast.LENGTH_SHORT).show(); }
            }
        });
        root.addView(pickJsonBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 120));

        final TextView jsonStatus = new TextView(this);
        jsonStatus.setId(1003);
        jsonStatus.setTextColor(Color.parseColor("#a6e3a1"));
        jsonStatus.setTextSize(14);
        jsonStatus.setPadding(0, 10, 0, 10);
        String currentJson = prefs.getString("custom_layout_json", "");
        jsonStatus.setText(currentJson.isEmpty() ? "Файл не выбран (стандартная раскладка)" : "✅ Пользовательская раскладка загружена!");
        root.addView(jsonStatus, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 80));

        Button clearJsonBtn = new Button(this);
        clearJsonBtn.setText("❌ Сбросить раскладку");
        clearJsonBtn.setBackgroundColor(Color.parseColor("#f38ba8"));
        clearJsonBtn.setTextColor(Color.parseColor("#1e1e2e"));
        clearJsonBtn.setTextSize(14);
        clearJsonBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                prefs.edit().remove("custom_layout_json").apply();
                jsonStatus.setText("Файл сброшен. Будет использоваться стандартная раскладка.");
            }
        });
        root.addView(clearJsonBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 100));

        addDivider(root);

        // === ДИНАМИЧЕСКАЯ ВЫСОТА РЯДОВ ===
        TextView rowTitle = new TextView(this);
        rowTitle.setText("Высота рядов клавиатуры");
        rowTitle.setTextColor(Color.parseColor("#89b4fa"));
        rowTitle.setTextSize(18);
        rowTitle.setPadding(0, 20, 0, 10);
        root.addView(rowTitle);

        int numRows = 9;
        if (!currentJson.isEmpty()) {
            try {
                org.json.JSONObject obj = new org.json.JSONObject(currentJson);
                org.json.JSONArray rows = obj.optJSONArray("en_rows");
                if (rows == null) rows = obj.optJSONArray("ru_rows");
                if (rows == null) rows = obj.optJSONArray("rows");
                if (rows != null) numRows = rows.length();
            } catch (Exception e) {}
        }

        for (int i = 0; i < numRows; i++) {
            int defH = (i == 0 || i == 1) ? 100 : 130;
            addSlider(root, "Ряд " + (i + 1) + " (px)", "row_height_" + i, 60, 200, prefs.getInt("row_height_" + i, defH));
        }

        addDivider(root);

        Button saveBtn = new Button(this);
        saveBtn.setText("SAVE & RESTART KEYBOARD");
        saveBtn.setBackgroundColor(Color.parseColor("#89b4fa"));
        saveBtn.setTextColor(Color.parseColor("#1e1e2e"));
        saveBtn.setTextSize(18);
        saveBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Toast.makeText(SettingsActivity.this, "Settings saved.", Toast.LENGTH_SHORT).show();
                Intent intent = new Intent(android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                finish();
            }
        });
        root.addView(saveBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 140));

        // Добавляем root в scrollView и устанавливаем scrollView как содержимое
        scrollView.addView(root);
        setContentView(scrollView);
    }

    private void addTitle(LinearLayout root, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.parseColor("#89b4fa"));
        tv.setTextSize(24);
        tv.setPadding(0, 0, 0, 20);
        root.addView(tv);
    }

    private void addDivider(LinearLayout root) {
        View v = new View(this);
        v.setBackgroundColor(Color.parseColor("#45475a"));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 4);
        lp.topMargin = 30; lp.bottomMargin = 30;
        root.addView(v, lp);
    }

    private void addSlider(LinearLayout root, String label, final String prefKey, int min, int max, int initial) {
        final TextView tv = new TextView(this);
        tv.setText(label + ": " + initial);
        tv.setTextColor(Color.parseColor("#cdd6f4"));
        tv.setTextSize(16);
        tv.setPadding(0, 10, 0, 10);
        root.addView(tv);

        SeekBar sb = new SeekBar(this);
        sb.setMax(max - min);
        sb.setProgress(initial - min);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                int val = progress + min;
                tv.setText(label + ": " + val);
                if (fromUser) prefs.edit().putInt(prefKey, val).apply();
            }
            public void onStartTrackingTouch(SeekBar sb) {}
            public void onStopTrackingTouch(SeekBar sb) {}
        });
        root.addView(sb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 100));
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 1001 && resultCode == RESULT_OK && data != null && data.getData() != null) {
            try {
                java.io.InputStream inputStream = getContentResolver().openInputStream(data.getData());
                java.util.Scanner scanner = new java.util.Scanner(inputStream).useDelimiter("\\A");
                String jsonText = scanner.hasNext() ? scanner.next() : "";
                scanner.close(); inputStream.close();
                new org.json.JSONObject(jsonText); 
                prefs.edit().putString("custom_layout_json", jsonText).apply();
                TextView status = findViewById(1003);
                if (status != null) {
                    status.setTextColor(Color.parseColor("#a6e3a1"));
                    status.setText("✅ Раскладка успешно загружена из файла!");
                }
            } catch (Exception e) {
                TextView status = findViewById(1003);
                if (status != null) {
                    status.setTextColor(Color.parseColor("#f38ba8"));
                    status.setText("❌ Ошибка: " + e.getMessage());
                }
            }
        }
    }
}
