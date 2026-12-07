package org.terminalime;

import android.inputmethodservice.InputMethodService;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;
import android.graphics.Color;
import android.graphics.Typeface;
import android.content.SharedPreferences;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.content.Context;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

public class TerminalIME extends InputMethodService {

    private static final String TAG = "TerminalIME";
    private static final int SWIPE_THRESHOLD = 80;
    private static final long REPEAT_START_DELAY = 400;
    private static final long REPEAT_INTERVAL = 60;
    private static final long SHIFT_LONG_PRESS = 500;
    private static final long SPACE_LONG_PRESS = 400;
    private static final long CLEAR_CLIP_DELAY = 2000;

    private LinearLayout keyboardView;
    private String lang = "en";
    private boolean shiftActive = false;
    private boolean ctrlActive = false;
    private boolean capsLock = false;
    private boolean symMode = false;
    private Button spaceBtn, micBtn, clipBtn;
    private float lastTouchX = 0;
    private long spaceDownTime = 0;
    private long lastClearClipTime = 0;

    private SharedPreferences prefs;
    private int keyHeight = 130;
    private int fontSize = 18;
    private int gapSizeH = 4;
    private int gapSizeV = 4;
    private int cornerRadius = 12;
    private boolean vibrateEnabled = true;
    private int vibrateDuration = 20;
    private int clipboardHistorySize = 20;
    private Vibrator vibrator;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable repeatRunnable;
    private String repeatText;
    private boolean pendingRebuild = false;

    private Runnable shiftLongRunnable;
    private boolean shiftLongFired = false;

    private SpeechRecognizer recognizer;
    private boolean recognizing = false;

    private ClipboardManager clipboardManager;
    private List<String> clipboardHistory = new ArrayList<>();
    private int currentClipIndex = 0;
    private int clipTextOffset = 0;
    private android.view.inputmethod.EditorInfo currentEditorInfo;
    private static final int CLIP_CHARS_PER_PAGE = 40;

    private PopupWindow keyPreviewPopup;
    private TextView keyPreviewText;
    private PopupWindow emojiPopup;

    // Кастомная раскладка из JSON (отдельно для каждого языка)
    private List<List<String>> customENRows = null;
    private List<List<String>> customRURows = null;
    private List<List<String>> customSymRows = null;


    // Клавиши с темной рамкой (функциональные)
    private static final java.util.Set<String> FUNCTIONAL_KEYS = new java.util.HashSet<>(java.util.Arrays.asList(
        "@mic", "@emoji", "@space", "@enter", "@back", "@sym", "@lang", "@copy", "@paste", "@cut"
        // Esc, Tab и стрелки теперь имеют стандартную светлую рамку
    ));

    private static final String[][] LAYOUT_EN = {
        {"q","w","e","r","t","y","u","i","o","p"},
        {"a","s","d","f","g","h","j","k","l"},
        {"z","x","c","v","b","n","m"}
    };

    private static final String[][] LAYOUT_RU = {
        {"\u0439","\u0446","\u0443","\u043a","\u0435","\u043d","\u0433","\u0448","\u0449","\u0437","\u0445","\u044a"},
        {"\u0444","\u044b","\u0432","\u0430","\u043f","\u0440","\u043e","\u043b","\u0434","\u0436","\u044d"},
        {"\u044f","\u0447","\u0441","\u043c","\u0438","\u0442","\u044c","\u0431","\u044e","\u0451"}
    };

    private static final String[][] LAYOUT_SYM = {
        {"~","!","@","#","$","%","^","&","*","(",")","_","+"},
        {"\\","|","/","[","]","{","}","<",">",":",";"},
        {"`","?","\"","'",",",".","-","="}
    };

    private static final String[] NUM_ROW = {"1","2","3","4","5","6","7","8","9","0"};

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences("terminal_ime_prefs", MODE_PRIVATE);
        loadSettings();
        initVibrator();
        initClipboard();
        initKeyPreview();
    }

    private void initKeyPreview() {
        keyPreviewText = new TextView(this);
        keyPreviewText.setTextColor(Color.parseColor("#cdd6f4"));
        keyPreviewText.setTextSize(fontSize + 4);
        keyPreviewText.setTypeface(Typeface.MONOSPACE);
        keyPreviewText.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        keyPreviewText.setBackgroundColor(Color.parseColor("#45475a"));
        keyPreviewPopup = new PopupWindow(keyPreviewText, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        keyPreviewPopup.setClippingEnabled(false);
    }

    private void showKeyPreview(View anchor, String text) {
        if (keyPreviewPopup == null || anchor == null) return;
        keyPreviewText.setText(text);
        
        // Динамически применяем рамку и закругление с актуальными настройками
        android.graphics.drawable.GradientDrawable previewDrawable = new android.graphics.drawable.GradientDrawable();
        previewDrawable.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        previewDrawable.setCornerRadius(cornerRadius); // Используем радиус из настроек
        previewDrawable.setColor(Color.parseColor("#45475a"));
        previewDrawable.setStroke(2, Color.parseColor("#89b4fa")); // Светлая рамка, как у обычных клавиш
        keyPreviewText.setBackground(previewDrawable);
        keyPreviewText.setPadding(15, 10, 15, 10); // Внутренние отступы, чтобы текст не прилипал к рамке

        int popupHeight = anchor.getHeight() * 2;
        int popupWidth = anchor.getWidth() > 0 ? anchor.getWidth() : keyHeight;
        keyPreviewPopup.setWidth(popupWidth);
        keyPreviewPopup.setHeight(popupHeight);
        keyPreviewPopup.showAsDropDown(anchor, 0, -popupHeight - 10);
    }

    private void hideKeyPreview() {
        if (keyPreviewPopup != null && keyPreviewPopup.isShowing()) {
            keyPreviewPopup.dismiss();
        }
    }

    private void initVibrator() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibratorManager vm = (VibratorManager) getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
            if (vm != null) vibrator = vm.getDefaultVibrator();
        } else {
            vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        }
    }

    private void loadSettings() {
        keyHeight = prefs.getInt("key_height", 130);
        fontSize = prefs.getInt("font_size", 18);
        gapSizeH = prefs.getInt("gap_size_h", 4);
        gapSizeV = prefs.getInt("gap_size_v", 4);
        cornerRadius = prefs.getInt("corner_radius", 12);
        vibrateEnabled = prefs.getBoolean("vibrate_enabled", true);
        vibrateDuration = prefs.getInt("vibrate_duration", 20);
        lang = prefs.getString("default_lang", "en");
        clipboardHistorySize = prefs.getInt("clipboard_history_size", 20);
        loadClipboardHistory();
        loadCustomLayout();
    }

    private void loadClipboardHistory() {
        String saved = prefs.getString("clipboard_history", "");
        clipboardHistory.clear();
        if (!saved.isEmpty()) {
            String[] items = saved.split("\n");
            for (String item : items) {
                if (!item.isEmpty()) clipboardHistory.add(item);
            }
        }
        currentClipIndex = 0;
    }

    private void saveClipboardHistory() {
        StringBuilder sb = new StringBuilder();
        for (String item : clipboardHistory) {
            sb.append(item).append("\n");
        }
        prefs.edit().putString("clipboard_history", sb.toString()).apply();
    }

        private void loadCustomLayout() {
        customENRows = null;
        customRURows = null;
        customSymRows = null;
        String jsonStr = prefs.getString("custom_layout_json", "");
        if (jsonStr == null || jsonStr.trim().isEmpty()) {
            Log.d(TAG, "Custom layout JSON is empty, using defaults");
            return;
        }
        try {
            org.json.JSONObject obj = new org.json.JSONObject(jsonStr);
            
            // Загружаем ОБА варианта раскладки (для EN и RU)
            customENRows = parseRows(obj.optJSONArray("en_rows"));
            customRURows = parseRows(obj.optJSONArray("ru_rows"));
            
            // Fallback на общий "rows" если специфичных нет
            if (customENRows == null && customRURows == null) {
                List<List<String>> commonRows = parseRows(obj.optJSONArray("rows"));
                customENRows = commonRows;
                customRURows = commonRows;
            }
            
            customSymRows = parseRows(obj.optJSONArray("sym_rows"));
            Log.d(TAG, "Custom layout loaded: EN=" + (customENRows != null) + ", RU=" + (customRURows != null));
        } catch (Exception e) {
            Log.e(TAG, "Layout JSON parse error", e);
        }
    }

    private List<List<String>> parseRows(org.json.JSONArray arr) {
        if (arr == null) return null;
        List<List<String>> rows = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            org.json.JSONArray rowArr = arr.optJSONArray(i);
            if (rowArr == null) continue;
            List<String> row = new ArrayList<>();
            for (int j = 0; j < rowArr.length(); j++) {
                row.add(rowArr.optString(j, ""));
            }
            rows.add(row);
        }
        return rows.isEmpty() ? null : rows;
    }

    private void initClipboard() {
        clipboardManager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboardManager != null) {
            clipboardManager.addPrimaryClipChangedListener(new ClipboardManager.OnPrimaryClipChangedListener() {
                @Override
                public void onPrimaryClipChanged() {
                    if (!clipboardManager.hasPrimaryClip()) return;
                    ClipData clip = clipboardManager.getPrimaryClip();
                    if (clip == null || clip.getItemCount() == 0) return;
                    CharSequence text = clip.getItemAt(0).getText();
                    if (text != null && !text.toString().isEmpty()) {
                        addToHistory(text.toString());
                    }
                }
            });
        }
    }

    private void addToHistory(String text) {
        clipboardHistory.remove(text);
        clipboardHistory.add(0, text);
        if (clipboardHistory.size() > clipboardHistorySize) {
            clipboardHistory.remove(clipboardHistory.size() - 1);
        }
        currentClipIndex = 0;
        clipTextOffset = 0;
        saveClipboardHistory();
        updateClipboardButton();
    }

    private void vibrate() {
        Log.d(TAG, "VIBRATE DEBUG: enabled=" + vibrateEnabled + ", vibratorIsNull=" + (vibrator == null));
        if (!vibrateEnabled || vibrator == null) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(vibrateDuration, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                vibrator.vibrate(vibrateDuration);
            }
        } catch (Exception e) {
            Log.e(TAG, "Vibrate error", e);
        }
    }

    @Override
    public View onCreateInputView() {
        keyboardView = new LinearLayout(this);
        keyboardView.setOrientation(LinearLayout.VERTICAL);
        keyboardView.setBackgroundColor(Color.parseColor("#1e1e2e"));
        buildKeyboard();
        return keyboardView;
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        currentEditorInfo = info;
        // Перечитываем настройки и JSON при каждом показе клавиатуры
        loadSettings();
        loadCustomLayout();
        if (keyboardView != null) {
            buildKeyboard();
        }
    }

    private void buildKeyboard() {
        if (customENRows != null || customRURows != null) {
            buildCustomKeyboard();
            return;
        }
        buildDefaultKeyboard();
    }

    private void buildDefaultKeyboard() {
        keyboardView.removeAllViews();
        shiftLongFired = false;

        // Ряд 0: Буфер обмена + Очистка
        LinearLayout clipRow = new LinearLayout(this);
        clipRow.setOrientation(LinearLayout.HORIZONTAL);
        clipRow.setBackgroundColor(Color.parseColor("#1e1e2e"));

        clipBtn = createStyledButton("\uD83D\uDCCB [0/0] \u0411\u0443\u0444\u0435\u0440 \u043f\u0443\u0441\u0442", keyHeight - 2 * gapSizeV, Color.parseColor("#45475a"));
        clipBtn.setOnTouchListener(new View.OnTouchListener() {
            private float startX, startY;
            private long startTime;
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = event.getX();
                        startY = event.getY();
                        startTime = System.currentTimeMillis();
                        updateButtonColor(v, Color.parseColor("#89b4fa"));
                        return true;
                    case MotionEvent.ACTION_UP:
                        updateButtonColor(v, Color.parseColor("#45475a"));
                        float dx = event.getX() - startX;
                        float dy = event.getY() - startY;
                        long duration = System.currentTimeMillis() - startTime;
                        vibrate();
                        if (duration > 500 && Math.abs(dx) < 50 && Math.abs(dy) < 50) {
                            showClipboardPopup();
                        } else if (duration <= 500 && Math.abs(dx) < 50 && Math.abs(dy) < 50) {
                            insertClipboard();
                        } else if (Math.abs(dx) > 50 && Math.abs(dx) > Math.abs(dy)) {
                            if (dx < 0 && currentClipIndex < clipboardHistory.size() - 1) {
                                currentClipIndex++;
                                clipTextOffset = 0;
                                updateClipboardButton();
                            } else if (dx > 0 && currentClipIndex > 0) {
                                currentClipIndex--;
                                clipTextOffset = 0;
                                updateClipboardButton();
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        updateButtonColor(v, Color.parseColor("#45475a"));
                        return true;
                }
                return false;
            }
        });
        clipRow.addView(clipBtn, createLp(8, keyHeight - 2 * gapSizeV));

        final Button clearClipBtn = createStyledButton("\uD83D\uDDD1", keyHeight - 2 * gapSizeV, Color.parseColor("#45475a"));
        clearClipBtn.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        updateButtonColor(v, Color.parseColor("#89b4fa"));
                        return true;
                    case MotionEvent.ACTION_UP:
                        updateButtonColor(v, Color.parseColor("#45475a"));
                        vibrate();
                        long now = System.currentTimeMillis();
                        if (now - lastClearClipTime < CLEAR_CLIP_DELAY) {
                            clipboardHistory.clear();
                            currentClipIndex = 0;
                            clipTextOffset = 0;
                            saveClipboardHistory();
                            updateClipboardButton();
                            lastClearClipTime = 0;
                            clearClipBtn.setText("\uD83D\uDDD1");
                        } else {
                            lastClearClipTime = now;
                            clearClipBtn.setText("\u0415\u0449\u0451 \u0440\u0430\u0437?");
                            handler.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    clearClipBtn.setText("\uD83D\uDDD1");
                                }
                            }, 2000);
                        }
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        updateButtonColor(v, Color.parseColor("#45475a"));
                        return true;
                }
                return false;
            }
        });
        clipRow.addView(clearClipBtn, createLp(1, keyHeight - 2 * gapSizeV));

        keyboardView.addView(clipRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, keyHeight - 2 * gapSizeV));
        updateClipboardButton();

        // Ряд 1: Esc Tab стрелки SYM LANG
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setBackgroundColor(Color.parseColor("#1e1e2e"));

        String[] topKeys = {"Esc", "Tab", "\u25C0", "\u25BC", "\u25B2", "\u25B6", symMode ? "ABC" : "SYM", lang.toUpperCase()};
        for (String key : topKeys) {
            Button btn = createStyledButton(key, keyHeight - 2 * gapSizeV, Color.parseColor("#45475a"));
            final String k = key;
            if (key.equals("\u25C0") || key.equals("\u25BC") || key.equals("\u25B2") || key.equals("\u25B6")) {
                attachArrowRepeat(btn, k);
            } else {
                btn.setOnTouchListener(new View.OnTouchListener() {
                    @Override
                    public boolean onTouch(View v, MotionEvent event) {
                        switch (event.getAction()) {
                            case MotionEvent.ACTION_DOWN:
                                updateButtonColor(v, Color.parseColor("#89b4fa"));
                                return true;
                            case MotionEvent.ACTION_UP:
                                updateButtonColor(v, Color.parseColor("#45475a"));
                                vibrate();
                                handleTopKey(k);
                                return true;
                            case MotionEvent.ACTION_CANCEL:
                                updateButtonColor(v, Color.parseColor("#45475a"));
                                return true;
                        }
                        return false;
                    }
                });
            }
            topBar.addView(btn, createLp(1, keyHeight - 2 * gapSizeV));
        }
        keyboardView.addView(topBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, keyHeight - 2 * gapSizeV));

        // Ряд 2: ЦИФРЫ
        LinearLayout numRow = new LinearLayout(this);
        numRow.setOrientation(LinearLayout.HORIZONTAL);
        numRow.setBackgroundColor(Color.parseColor("#1e1e2e"));
        for (String key : NUM_ROW) {
            Button btn = createStyledButton(key, keyHeight - 2 * gapSizeV, Color.parseColor("#45475a"));
            attachRepeat(btn, key);
            numRow.addView(btn, createLp(1, keyHeight - 2 * gapSizeV));
        }
        keyboardView.addView(numRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, keyHeight - 2 * gapSizeV));

        // Ряды 3-5: буквы или символы
        String[][] layout;
        if (symMode) {
            layout = LAYOUT_SYM;
        } else {
            layout = lang.equals("en") ? LAYOUT_EN : LAYOUT_RU;
        }

        int rowIndex = 0;
        for (String[] row : layout) {
            LinearLayout rowView = new LinearLayout(this);
            rowView.setOrientation(LinearLayout.HORIZONTAL);
            rowView.setBackgroundColor(Color.parseColor("#1e1e2e"));
            rowView.setGravity(Gravity.CENTER_VERTICAL); // КРИТИЧЕСКИ ВАЖНО: выравнивает все кнопки в ряду по центру
            
            for (String key : row) {
                Button btn = createStyledButton(key, keyHeight, Color.parseColor("#45475a"));
                attachRepeat(btn, key);
                rowView.addView(btn, createLp(1, keyHeight));
            }
            keyboardView.addView(rowView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, keyHeight));
        }

        // Ряд 6: ⇧ " ' : ; - = ⌫
        LinearLayout symRow = new LinearLayout(this);
        symRow.setOrientation(LinearLayout.HORIZONTAL);
        symRow.setBackgroundColor(Color.parseColor("#1e1e2e"));

        Button shiftBtn = createStyledButton("\u21E7", keyHeight - 2 * gapSizeV,
                (capsLock || shiftActive) ? Color.parseColor("#89b4fa") : Color.parseColor("#45475a"));
        shiftBtn.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        shiftLongFired = false;
                        updateButtonColor(v, Color.parseColor("#89b4fa"));
                        if (shiftLongRunnable == null) {
                            shiftLongRunnable = new Runnable() {
                                @Override
                                public void run() {
                                    shiftLongFired = true;
                                    capsLock = !capsLock;
                                    shiftActive = false;
                                    vibrate();
                                    buildKeyboard();
                                }
                            };
                        }
                        handler.postDelayed(shiftLongRunnable, SHIFT_LONG_PRESS);
                        return true;
                    case MotionEvent.ACTION_UP:
                        updateButtonColor(v, (capsLock || shiftActive) ? Color.parseColor("#89b4fa") : Color.parseColor("#45475a"));
                        handler.removeCallbacks(shiftLongRunnable);
                        if (!shiftLongFired) {
                            vibrate();
                            if (capsLock) {
                                capsLock = false;
                            } else {
                                shiftActive = !shiftActive;
                            }
                            buildKeyboard();
                        }
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        updateButtonColor(v, (capsLock || shiftActive) ? Color.parseColor("#89b4fa") : Color.parseColor("#45475a"));
                        handler.removeCallbacks(shiftLongRunnable);
                        return true;
                }
                return false;
            }
        });
        symRow.addView(shiftBtn, createLp(1, keyHeight - 2 * gapSizeV));

        String[] symKeys = {"\"","'",":",";","-","="};
        for (String key : symKeys) {
            Button btn = createStyledButton(key, keyHeight - 2 * gapSizeV, Color.parseColor("#45475a"));
            attachRepeat(btn, key);
            symRow.addView(btn, createLp(1, keyHeight - 2 * gapSizeV));
        }

        Button backBtn = createStyledButton("\u232b", keyHeight - 2 * gapSizeV, Color.parseColor("#45475a"));
        attachRepeat(backBtn, "\u232b");
        symRow.addView(backBtn, createLp(1, keyHeight - 2 * gapSizeV));

        keyboardView.addView(symRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, keyHeight - 2 * gapSizeV));

        // Ряд 7: 🎤 😊 , ␣ . ⏎
        LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setBackgroundColor(Color.parseColor("#1e1e2e"));

        micBtn = createStyledButton("\uD83C\uDFA4", keyHeight, recognizing ? Color.parseColor("#f9e2af") : Color.parseColor("#45475a"));
        micBtn.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        updateButtonColor(v, Color.parseColor("#89b4fa"));
                        return true;
                    case MotionEvent.ACTION_UP:
                        updateButtonColor(v, recognizing ? Color.parseColor("#f9e2af") : Color.parseColor("#45475a"));
                        vibrate();
                        toggleVoiceInput();
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        updateButtonColor(v, recognizing ? Color.parseColor("#f9e2af") : Color.parseColor("#45475a"));
                        return true;
                }
                return false;
            }
        });
        bottomBar.addView(micBtn, createLp(1, keyHeight));

        Button emojiBtn = createStyledButton("\uD83D\uDE0A", keyHeight, Color.parseColor("#45475a"));
        emojiBtn.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        updateButtonColor(v, Color.parseColor("#89b4fa"));
                        return true;
                    case MotionEvent.ACTION_UP:
                        updateButtonColor(v, Color.parseColor("#45475a"));
                        vibrate();
                        Toast.makeText(TerminalIME.this, "Emoji panel - soon", Toast.LENGTH_SHORT).show();
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        updateButtonColor(v, Color.parseColor("#45475a"));
                        return true;
                }
                return false;
            }
        });
        bottomBar.addView(emojiBtn, createLp(1, keyHeight));

        Button commaBtn = createStyledButton(",", keyHeight, Color.parseColor("#45475a"));
        attachRepeat(commaBtn, ",");
        bottomBar.addView(commaBtn, createLp(1, keyHeight));

        spaceBtn = createStyledButton("\u25C0 " + lang.toUpperCase() + " \u25B6", keyHeight, Color.parseColor("#45475a"));
        spaceBtn.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        lastTouchX = event.getX();
                        spaceDownTime = System.currentTimeMillis();
                        updateButtonColor(v, Color.parseColor("#89b4fa"));
                        stopRepeat();
                        commitText(" ");
                        repeatRunnable = new Runnable() {
                            @Override
                            public void run() {
                                commitText(" ");
                                vibrate();
                                handler.postDelayed(this, REPEAT_INTERVAL);
                            }
                        };
                        handler.postDelayed(repeatRunnable, SPACE_LONG_PRESS);
                        return true;
                    case MotionEvent.ACTION_UP:
                        updateButtonColor(v, Color.parseColor("#45475a"));
                        stopRepeat();
                        long holdTime = System.currentTimeMillis() - spaceDownTime;
                        float deltaX = event.getX() - lastTouchX;
                        if (holdTime >= SPACE_LONG_PRESS) {
                            vibrate();
                        } else if (Math.abs(deltaX) > SWIPE_THRESHOLD) {
                            vibrate();
                            switchLanguage();
                        } else {
                            vibrate();
                        }
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        updateButtonColor(v, Color.parseColor("#45475a"));
                        stopRepeat();
                        return true;
                }
                return false;
            }
        });
        bottomBar.addView(spaceBtn, createLp(3, keyHeight));

        Button dotBtn = createStyledButton(".", keyHeight, Color.parseColor("#45475a"));
        attachRepeat(dotBtn, ".");
        bottomBar.addView(dotBtn, createLp(1, keyHeight));

        Button enterBtn = createStyledButton("\u23CE", keyHeight, Color.parseColor("#45475a"));
        enterBtn.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        updateButtonColor(v, Color.parseColor("#89b4fa"));
                        vibrate();
                        stopRepeat();
                        sendEnterKey();
                        repeatRunnable = new Runnable() {
                            @Override
                            public void run() {
                                sendEnterKey();
                                vibrate();
                                handler.postDelayed(this, REPEAT_INTERVAL);
                            }
                        };
                        handler.postDelayed(repeatRunnable, REPEAT_START_DELAY);
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        updateButtonColor(v, Color.parseColor("#45475a"));
                        stopRepeat();
                        return true;
                }
                return false;
            }
        });
        bottomBar.addView(enterBtn, createLp(2, keyHeight));

        keyboardView.addView(bottomBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, keyHeight));
    }

    private void buildCustomKeyboard() {
        keyboardView.removeAllViews();
        shiftLongFired = false;
        // Выбираем раскладку в зависимости от текущего языка (только при нажатии @lang!)
        List<List<String>> langRows = lang.equals("ru") ? customRURows : customENRows;
        List<List<String>> rows = getMergedRows(symMode, langRows, customSymRows);
        for (int i = 0; i < rows.size(); i++) {
            List<String> row = rows.get(i);
            // Вычисляем высоту ряда из настроек
            int rowHeight = prefs.getInt("row_height_" + i, this.keyHeight);
            // Высота самой кнопки = высота ряда МИНУС верхний и нижний отступы
            int btnHeight = rowHeight - 2 * gapSizeV;
LinearLayout rowView = new LinearLayout(this);
            rowView.setOrientation(LinearLayout.HORIZONTAL);
            rowView.setBackgroundColor(Color.parseColor("#1e1e2e"));
            rowView.setGravity(Gravity.CENTER_VERTICAL); // КРИТИЧЕСКИ ВАЖНО: выравнивает все кнопки в ряду по центру
            
            // Динамическая высота для каждого конкретного ряда из настроек
boolean clipRow = false;
            for (String k : row) if (k.equals("@clipboard")) { clipRow = true; break; }
            if (clipRow) {
                clipBtn = createStyledButton("\uD83D\uDCCB [0/0]", btnHeight, Color.parseColor("#45475a"));
                clipBtn.setOnTouchListener(new View.OnTouchListener() {
                    private float sx, sy; private long st;
                    @Override public boolean onTouch(View v, MotionEvent e) {
                        if (e.getAction() == MotionEvent.ACTION_DOWN) { sx = e.getX(); sy = e.getY(); st = System.currentTimeMillis(); updateButtonColor(v, Color.parseColor("#89b4fa")); return true; }
                        if (e.getAction() == MotionEvent.ACTION_UP) {
                            updateButtonColor(v, Color.parseColor("#45475a"));
                            float dx = e.getX() - sx, dy = e.getY() - sy;
                            long d = System.currentTimeMillis() - st;
                            vibrate();
                            if (d > 500 && Math.abs(dx) < 50 && Math.abs(dy) < 50) showClipboardPopup();
                            else if (d <= 500 && Math.abs(dx) < 50 && Math.abs(dy) < 50) insertClipboard();
                            else if (Math.abs(dx) > 50 && Math.abs(dx) > Math.abs(dy)) {
                                if (dx < 0 && currentClipIndex < clipboardHistory.size() - 1) { currentClipIndex++; clipTextOffset = 0; updateClipboardButton(); }
                                else if (dx > 0 && currentClipIndex > 0) { currentClipIndex--; clipTextOffset = 0; updateClipboardButton(); }
                            }
                            return true;
                        }
                        if (e.getAction() == MotionEvent.ACTION_CANCEL) { updateButtonColor(v, Color.parseColor("#45475a")); return true; }
                        return false;
                    }
                });
                rowView.addView(clipBtn, createLp(8, btnHeight));
                final Button cc = createStyledButton("\uD83D\uDDD1", btnHeight, Color.parseColor("#45475a"));
                cc.setOnTouchListener(new View.OnTouchListener() {
                    @Override public boolean onTouch(View v, MotionEvent e) {
                        if (e.getAction() == MotionEvent.ACTION_DOWN) { updateButtonColor(v, Color.parseColor("#89b4fa")); return true; }
                        if (e.getAction() == MotionEvent.ACTION_UP) {
                            updateButtonColor(v, Color.parseColor("#45475a"));
                            vibrate();
                            long now = System.currentTimeMillis();
                            if (now - lastClearClipTime < CLEAR_CLIP_DELAY) {
                                clipboardHistory.clear(); currentClipIndex = 0; clipTextOffset = 0;
                                saveClipboardHistory(); updateClipboardButton(); lastClearClipTime = 0; cc.setText("\uD83D\uDDD1");
                            } else {
                                lastClearClipTime = now; cc.setText("\u0415\u0449\u0451 \u0440\u0430\u0437?");
                                handler.postDelayed(new Runnable() { @Override public void run() { cc.setText("\uD83D\uDDD1"); } }, 2000);
                            }
                            return true;
                        }
                        if (e.getAction() == MotionEvent.ACTION_CANCEL) { updateButtonColor(v, Color.parseColor("#45475a")); return true; }
                        return false;
                    }
                });
                rowView.addView(cc, createLp(1, btnHeight));
                keyboardView.addView(rowView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, rowHeight));
                updateClipboardButton();
                continue;
            }
            for (String key : row) {
                if (key.equals("@shift")) {
                    Button b = createStyledButton("\u21E7", btnHeight, (capsLock || shiftActive) ? Color.parseColor("#89b4fa") : Color.parseColor("#45475a"));
                    b.setOnTouchListener(new View.OnTouchListener() {
                        @Override public boolean onTouch(View v, MotionEvent e) {
                            if (e.getAction() == MotionEvent.ACTION_DOWN) { shiftLongFired = false; updateButtonColor(v, Color.parseColor("#89b4fa"));
                                if (shiftLongRunnable == null) shiftLongRunnable = new Runnable() { @Override public void run() { shiftLongFired = true; capsLock = !capsLock; shiftActive = false; vibrate(); buildKeyboard(); } };
                                handler.postDelayed(shiftLongRunnable, SHIFT_LONG_PRESS); return true; }
                            if (e.getAction() == MotionEvent.ACTION_UP) { updateButtonColor(v, (capsLock || shiftActive) ? Color.parseColor("#89b4fa") : Color.parseColor("#45475a"));
                                handler.removeCallbacks(shiftLongRunnable);
                                if (!shiftLongFired) { vibrate(); if (capsLock) capsLock = false; else shiftActive = !shiftActive; buildKeyboard(); } return true; }
                            if (e.getAction() == MotionEvent.ACTION_CANCEL) { updateButtonColor(v, (capsLock || shiftActive) ? Color.parseColor("#89b4fa") : Color.parseColor("#45475a")); handler.removeCallbacks(shiftLongRunnable); return true; }
                            return false;
                        }
                    });
                    rowView.addView(b, createLp(1, btnHeight));
                } else if (key.equals("Ctrl")) {
                    Button b = createStyledButton("Ctrl", btnHeight, ctrlActive ? Color.parseColor("#89b4fa") : Color.parseColor("#45475a"));
                    b.setOnTouchListener(new View.OnTouchListener() {
                        @Override public boolean onTouch(View v, MotionEvent e) {
                            if (e.getAction() == MotionEvent.ACTION_DOWN) { updateButtonColor(v, Color.parseColor("#89b4fa")); return true; }
                            if (e.getAction() == MotionEvent.ACTION_UP) {
                                updateButtonColor(v, ctrlActive ? Color.parseColor("#89b4fa") : Color.parseColor("#45475a"));
                                vibrate();
                                ctrlActive = !ctrlActive;
                                buildKeyboard();
                                return true;
                            }
                            if (e.getAction() == MotionEvent.ACTION_CANCEL) { updateButtonColor(v, ctrlActive ? Color.parseColor("#89b4fa") : Color.parseColor("#45475a")); return true; }
                            return false;
                        }
                    });
                    rowView.addView(b, createLp(2, btnHeight));
                } else if (key.equals("@space")) {
                    Button b = createStyledButton("\u25C0 " + lang.toUpperCase() + " \u25B6", btnHeight, Color.parseColor("#45475a"));
                    b.setOnTouchListener(new View.OnTouchListener() {
                        @Override public boolean onTouch(View v, MotionEvent e) {
                            if (e.getAction() == MotionEvent.ACTION_DOWN) { lastTouchX = e.getX(); spaceDownTime = System.currentTimeMillis(); updateButtonColor(v, Color.parseColor("#89b4fa"));
                                stopRepeat(); commitText(" ");
                                repeatRunnable = new Runnable() { @Override public void run() { commitText(" "); vibrate(); handler.postDelayed(this, REPEAT_INTERVAL); } };
                                handler.postDelayed(repeatRunnable, SPACE_LONG_PRESS); return true; }
                            if (e.getAction() == MotionEvent.ACTION_UP) { updateButtonColor(v, Color.parseColor("#45475a")); stopRepeat();
                                long h = System.currentTimeMillis() - spaceDownTime; float dx = e.getX() - lastTouchX;
                                if (h >= SPACE_LONG_PRESS) vibrate();
                                else if (Math.abs(dx) > SWIPE_THRESHOLD) { vibrate(); switchLanguage(); }
                                else vibrate();
                                return true; }
                            if (e.getAction() == MotionEvent.ACTION_CANCEL) { updateButtonColor(v, Color.parseColor("#45475a")); stopRepeat(); return true; }
                            return false;
                        }
                    });
                    rowView.addView(b, createLp(3, btnHeight));
                } else if (key.equals("@enter")) {
                    Button b = createStyledButton("\u23CE", btnHeight, Color.parseColor("#45475a"));
                    b.setOnTouchListener(new View.OnTouchListener() {
                        @Override public boolean onTouch(View v, MotionEvent e) {
                            if (e.getAction() == MotionEvent.ACTION_DOWN) { updateButtonColor(v, Color.parseColor("#89b4fa")); vibrate(); stopRepeat(); sendEnterKey();
                                repeatRunnable = new Runnable() { @Override public void run() { sendEnterKey(); vibrate(); handler.postDelayed(this, REPEAT_INTERVAL); } };
                                handler.postDelayed(repeatRunnable, REPEAT_START_DELAY); return true; }
                            if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) { updateButtonColor(v, Color.parseColor("#45475a")); stopRepeat(); return true; }
                            return false;
                        }
                    });
                    rowView.addView(b, createLp(2, btnHeight));
                } else if (key.equals("@back")) {
                    Button b = createStyledButton("\u232b", btnHeight, Color.parseColor("#45475a"));
                    attachRepeat(b, "\u232b");
                    rowView.addView(b, createLp(1, btnHeight));
                } else if (key.equals("@mic")) {
                    micBtn = createStyledButton("\uD83C\uDFA4", btnHeight, recognizing ? Color.parseColor("#f9e2af") : Color.parseColor("#45475a"));
                    micBtn.setOnTouchListener(new View.OnTouchListener() {
                        @Override public boolean onTouch(View v, MotionEvent e) {
                            if (e.getAction() == MotionEvent.ACTION_DOWN) { updateButtonColor(v, Color.parseColor("#89b4fa")); return true; }
                            if (e.getAction() == MotionEvent.ACTION_UP) { updateButtonColor(v, recognizing ? Color.parseColor("#f9e2af") : Color.parseColor("#45475a")); vibrate(); toggleVoiceInput(); return true; }
                            if (e.getAction() == MotionEvent.ACTION_CANCEL) { updateButtonColor(v, recognizing ? Color.parseColor("#f9e2af") : Color.parseColor("#45475a")); return true; }
                            return false;
                        }
                    });
                    rowView.addView(micBtn, createLp(1, btnHeight));

                } else if (key.equals("@emoji")) {
                    Button b = createStyledButton("\uD83D\uDE0A", btnHeight, Color.parseColor("#45475a"));
                    b.setOnTouchListener(new View.OnTouchListener() {
                        @Override public boolean onTouch(View v, MotionEvent e) {
                            if (e.getAction() == MotionEvent.ACTION_DOWN) { updateButtonColor(v, Color.parseColor("#89b4fa")); return true; }
                            if (e.getAction() == MotionEvent.ACTION_UP) { 
                                updateButtonColor(v, Color.parseColor("#45475a")); 
                                vibrate(); 
                                showEmojiPanel(keyboardView); // <-- Заменен Toast на вызов панели
                                return true; 
                            }
                            if (e.getAction() == MotionEvent.ACTION_CANCEL) { updateButtonColor(v, Color.parseColor("#45475a")); return true; }
                            return false;
                        }
                    });
                    rowView.addView(b, createLp(1, btnHeight));
                } else if (key.equals("@copy")) {
                    Button b = createStyledButton("\uD83D\uDCCB", btnHeight, Color.parseColor("#45475a")); // Иконка вместо текста
                    b.setOnTouchListener(new View.OnTouchListener() {
                        @Override public boolean onTouch(View v, MotionEvent e) {
                            if (e.getAction() == MotionEvent.ACTION_DOWN) { updateButtonColor(v, Color.parseColor("#89b4fa")); return true; }
                            if (e.getAction() == MotionEvent.ACTION_UP) { 
                                updateButtonColor(v, Color.parseColor("#45475a")); 
                                vibrate(); 
                                copyText(); 
                                return true; 
                            }
                            if (e.getAction() == MotionEvent.ACTION_CANCEL) { updateButtonColor(v, Color.parseColor("#45475a")); return true; }
                            return false;
                        }
                    });
                    rowView.addView(b, createLp(1, btnHeight));
                } else if (key.equals("@paste")) {
                    Button b = createStyledButton("\uD83D\uDCCC", btnHeight, Color.parseColor("#45475a"));
                    b.setOnTouchListener(new View.OnTouchListener() {
                        @Override public boolean onTouch(View v, MotionEvent e) {
                            if (e.getAction() == MotionEvent.ACTION_DOWN) { updateButtonColor(v, Color.parseColor("#89b4fa")); return true; }
                            if (e.getAction() == MotionEvent.ACTION_UP) { 
                                updateButtonColor(v, Color.parseColor("#45475a")); 
                                vibrate(); 
                                pasteText(); 
                                return true; 
                            }
                            if (e.getAction() == MotionEvent.ACTION_CANCEL) { updateButtonColor(v, Color.parseColor("#45475a")); return true; }
                            return false;
                        }
                    });
                    rowView.addView(b, createLp(1, btnHeight));
                } else if (key.equals("@cut")) {
                    Button b = createStyledButton("\u2702\uFE0F", btnHeight, Color.parseColor("#45475a"));
                    b.setOnTouchListener(new View.OnTouchListener() {
                        @Override public boolean onTouch(View v, MotionEvent e) {
                            if (e.getAction() == MotionEvent.ACTION_DOWN) { updateButtonColor(v, Color.parseColor("#89b4fa")); return true; }
                            if (e.getAction() == MotionEvent.ACTION_UP) { 
                                updateButtonColor(v, Color.parseColor("#45475a")); 
                                vibrate(); 
                                cutText(); 
                                return true; 
                            }
                            if (e.getAction() == MotionEvent.ACTION_CANCEL) { updateButtonColor(v, Color.parseColor("#45475a")); return true; }
                            return false;
                        }
                    });
                    rowView.addView(b, createLp(1, btnHeight));
                } else if (key.equals("@lang")) {
                    Button b = createStyledButton(lang.toUpperCase(), btnHeight, Color.parseColor("#45475a"));
                    b.setOnTouchListener(new View.OnTouchListener() {
                        @Override public boolean onTouch(View v, MotionEvent e) {
                            if (e.getAction() == MotionEvent.ACTION_DOWN) { updateButtonColor(v, Color.parseColor("#89b4fa")); return true; }
                            if (e.getAction() == MotionEvent.ACTION_UP) { updateButtonColor(v, Color.parseColor("#45475a")); vibrate(); switchLanguage(); return true; }
                            if (e.getAction() == MotionEvent.ACTION_CANCEL) { updateButtonColor(v, Color.parseColor("#45475a")); return true; }
                            return false;
                        }
                    });
                    rowView.addView(b, createLp(1, btnHeight));
                } else if (key.equals("@sym")) {
                    Button b = createStyledButton(symMode ? "ABC" : "SYM", btnHeight, Color.parseColor("#45475a"));
                    b.setOnTouchListener(new View.OnTouchListener() {
                        @Override public boolean onTouch(View v, MotionEvent e) {
                            if (e.getAction() == MotionEvent.ACTION_DOWN) { updateButtonColor(v, Color.parseColor("#89b4fa")); return true; }
                            if (e.getAction() == MotionEvent.ACTION_UP) { updateButtonColor(v, Color.parseColor("#45475a")); vibrate(); symMode = !symMode; buildKeyboard(); return true; }
                            if (e.getAction() == MotionEvent.ACTION_CANCEL) { updateButtonColor(v, Color.parseColor("#45475a")); return true; }
                            return false;
                        }
                    });
                    rowView.addView(b, createLp(1, btnHeight));
                } else if (key.equals("@copy")) {
                    Button b = createStyledButton("📋 Copy", btnHeight, Color.parseColor("#45475a"));
                    b.setOnTouchListener(new View.OnTouchListener() {
                        @Override public boolean onTouch(View v, MotionEvent e) {
                            if (e.getAction() == MotionEvent.ACTION_DOWN) { updateButtonColor(v, Color.parseColor("#89b4fa")); return true; }
                            if (e.getAction() == MotionEvent.ACTION_UP) { updateButtonColor(v, Color.parseColor("#45475a")); vibrate(); copySelection(); return true; }
                            if (e.getAction() == MotionEvent.ACTION_CANCEL) { updateButtonColor(v, Color.parseColor("#45475a")); return true; }
                            return false;
                        }
                    });
                    rowView.addView(b, createLp(1, btnHeight));
                } else if (key.equals("@paste")) {
                    Button b = createStyledButton("📌 Paste", btnHeight, Color.parseColor("#45475a"));
                    b.setOnTouchListener(new View.OnTouchListener() {
                        @Override public boolean onTouch(View v, MotionEvent e) {
                            if (e.getAction() == MotionEvent.ACTION_DOWN) { updateButtonColor(v, Color.parseColor("#89b4fa")); return true; }
                            if (e.getAction() == MotionEvent.ACTION_UP) { updateButtonColor(v, Color.parseColor("#45475a")); vibrate(); pasteClipboard(); return true; }
                            if (e.getAction() == MotionEvent.ACTION_CANCEL) { updateButtonColor(v, Color.parseColor("#45475a")); return true; }
                            return false;
                        }
                    });
                    rowView.addView(b, createLp(1, btnHeight));
                } else if (key.equals("@cut")) {
                    Button b = createStyledButton("✂ Cut", btnHeight, Color.parseColor("#45475a"));
                    b.setOnTouchListener(new View.OnTouchListener() {
                        @Override public boolean onTouch(View v, MotionEvent e) {
                            if (e.getAction() == MotionEvent.ACTION_DOWN) { updateButtonColor(v, Color.parseColor("#89b4fa")); return true; }
                            if (e.getAction() == MotionEvent.ACTION_UP) { updateButtonColor(v, Color.parseColor("#45475a")); vibrate(); cutSelection(); return true; }
                            if (e.getAction() == MotionEvent.ACTION_CANCEL) { updateButtonColor(v, Color.parseColor("#45475a")); return true; }
                            return false;
                        }
                    });
                    rowView.addView(b, createLp(1, btnHeight));
                } else if (key.equals("Esc") || key.equals("Tab") || key.equals("\u25C0") || key.equals("\u25BC") || key.equals("\u25B2") || key.equals("\u25B6")) {
                    Button b = createStyledButton(key, btnHeight, Color.parseColor("#45475a"));
                    final String kk = key;
                    if (key.equals("\u25C0") || key.equals("\u25BC") || key.equals("\u25B2") || key.equals("\u25B6")) {
                        attachArrowRepeat(b, kk);
                    } else {
                        b.setOnTouchListener(new View.OnTouchListener() {
                            @Override public boolean onTouch(View v, MotionEvent e) {
                                if (e.getAction() == MotionEvent.ACTION_DOWN) { updateButtonColor(v, Color.parseColor("#89b4fa")); return true; }
                                if (e.getAction() == MotionEvent.ACTION_UP) { updateButtonColor(v, Color.parseColor("#45475a")); vibrate(); handleTopKey(kk); return true; }
                                if (e.getAction() == MotionEvent.ACTION_CANCEL) { updateButtonColor(v, Color.parseColor("#45475a")); return true; }
                                return false;
                            }
                        });
                    }
                    rowView.addView(b, createLp(1, btnHeight));
                } else {
                    Button b = createStyledButton(key, btnHeight, Color.parseColor("#45475a"));
                    attachRepeat(b, key);
                    rowView.addView(b, createLp(1, btnHeight));
                }
            }
            keyboardView.addView(rowView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, rowHeight));
        }
    }

    private void sendEnterKey() {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            android.view.inputmethod.EditorInfo info = getCurrentInputEditorInfo();
            if (info != null) {
                int inputType = info.inputType;
                int imeOptions = info.imeOptions;

                // 1. Проверяем, является ли поле полем ввода пароля
                boolean isPassword = (inputType & android.text.InputType.TYPE_MASK_VARIATION) == android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                                     (inputType & android.text.InputType.TYPE_MASK_VARIATION) == android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD ||
                                     (inputType & android.text.InputType.TYPE_MASK_VARIATION) == android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD;

                // 2. Проверяем, является ли поле многострочным
                boolean isMultiLine = (inputType & android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0;

                // 3. Проверяем конкретное действие
                int action = imeOptions & android.view.inputmethod.EditorInfo.IME_MASK_ACTION;
                boolean hasAction = (action == android.view.inputmethod.EditorInfo.IME_ACTION_DONE ||
                                     action == android.view.inputmethod.EditorInfo.IME_ACTION_GO ||
                                     action == android.view.inputmethod.EditorInfo.IME_ACTION_NEXT ||
                                     action == android.view.inputmethod.EditorInfo.IME_ACTION_SEND ||
                                     action == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);

                // Логика: отправляем действие ТОЛЬКО если это пароль ИЛИ (есть действие И это не многострочное поле)
                if (isPassword || (hasAction && !isMultiLine)) {
                    ic.performEditorAction(action == android.view.inputmethod.EditorInfo.IME_ACTION_NONE ? android.view.inputmethod.EditorInfo.IME_ACTION_DONE : action);
                } else if ((imeOptions & android.view.inputmethod.EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) {
                    ic.sendKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_ENTER));
                    ic.sendKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_ENTER));
                } else {
                    // Обычный перенос строки для чатов, заметок и многострочных полей
                    ic.commitText("\n", 1);
                }
            } else {
                ic.commitText("\n", 1);
            }
        }
    }


    private void sendBackspaceKey() {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            CharSequence selected = ic.getSelectedText(0);
            if (selected != null && selected.length() > 0) {
                // Если текст выделен, удаляем его целиком
                ic.commitText("", 1);
            } else {
                // Иначе удаляем один символ слева от курсора (стандартный Backspace)
                ic.deleteSurroundingText(1, 0);
            }
        }
    }


    private void sendKeyWithOptionalCtrl(String key) {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            if (ctrlActive && key.length() == 1) {
                char c = key.charAt(0);
                int keyCode = 0;
                // Маппинг символов в KeyCode для отправки с META_CTRL_ON
                if (c >= 'a' && c <= 'z') keyCode = android.view.KeyEvent.KEYCODE_A + (c - 'a');
                else if (c >= 'A' && c <= 'Z') keyCode = android.view.KeyEvent.KEYCODE_A + (c - 'A');
                else if (c >= '0' && c <= '9') keyCode = android.view.KeyEvent.KEYCODE_0 + (c - '0');
                else if (c == ' ') keyCode = android.view.KeyEvent.KEYCODE_SPACE;
                else if (c == '.') keyCode = android.view.KeyEvent.KEYCODE_PERIOD;
                else if (c == ',') keyCode = android.view.KeyEvent.KEYCODE_COMMA;
                else if (c == '/') keyCode = android.view.KeyEvent.KEYCODE_SLASH;
                else if (c == '\\') keyCode = android.view.KeyEvent.KEYCODE_BACKSLASH;
                else if (c == '-') keyCode = android.view.KeyEvent.KEYCODE_MINUS;
                else if (c == '=') keyCode = android.view.KeyEvent.KEYCODE_EQUALS;
                else if (c == '[') keyCode = android.view.KeyEvent.KEYCODE_LEFT_BRACKET;
                else if (c == ']') keyCode = android.view.KeyEvent.KEYCODE_RIGHT_BRACKET;
                else if (c == ';') keyCode = android.view.KeyEvent.KEYCODE_SEMICOLON;
                else if (c == '\'') keyCode = android.view.KeyEvent.KEYCODE_APOSTROPHE;
                else if (c == '`') keyCode = android.view.KeyEvent.KEYCODE_GRAVE;

                if (keyCode != 0) {
                    long time = android.os.SystemClock.uptimeMillis();
                    ic.sendKeyEvent(new android.view.KeyEvent(time, time, android.view.KeyEvent.ACTION_DOWN, keyCode, 0, android.view.KeyEvent.META_CTRL_ON));
                    ic.sendKeyEvent(new android.view.KeyEvent(time, time, android.view.KeyEvent.ACTION_UP, keyCode, 0, android.view.KeyEvent.META_CTRL_ON));
                    ctrlActive = false; // Сбрасываем после одного нажатия (стандартное поведение Ctrl)
                    buildKeyboard();    // Обновляем UI, чтобы показать, что Ctrl выключен
                    return;
                }
            }
            // FALLBACK_MARKER: обычная от текста, если Ctrl не активен или символ не распознан
            ic.commitText(key, 1);
        }
    }

    private void attachArrowRepeat(Button btn, final String key) {
        btn.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        updateButtonColor(v, Color.parseColor("#89b4fa"));
                        vibrate();
                        stopRepeat();
                        sendArrowKey(key);
                        repeatRunnable = new Runnable() {
                            @Override
                            public void run() {
                                sendArrowKey(key);
                                vibrate();
                                handler.postDelayed(this, REPEAT_INTERVAL);
                            }
                        };
                        handler.postDelayed(repeatRunnable, REPEAT_START_DELAY);
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        updateButtonColor(v, Color.parseColor("#45475a"));
                        stopRepeat();
                        return true;
                }
                return false;
            }
        });
    }

    private void sendArrowKey(String key) {
        int keyCode = 0;
        switch (key) {
            case "\u25C0": keyCode = android.view.KeyEvent.KEYCODE_DPAD_LEFT; break;
            case "\u25BC": keyCode = android.view.KeyEvent.KEYCODE_DPAD_DOWN; break;
            case "\u25B2": keyCode = android.view.KeyEvent.KEYCODE_DPAD_UP; break;
            case "\u25B6": keyCode = android.view.KeyEvent.KEYCODE_DPAD_RIGHT; break;
        }
        if (keyCode != 0) {
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) {
                long now = android.os.SystemClock.uptimeMillis();
                android.view.KeyEvent down = new android.view.KeyEvent(now, now,
                    android.view.KeyEvent.ACTION_DOWN, keyCode, 0, 0,
                    android.view.KeyCharacterMap.VIRTUAL_KEYBOARD, 0,
                    android.view.KeyEvent.FLAG_SOFT_KEYBOARD | android.view.KeyEvent.FLAG_KEEP_TOUCH_MODE,
                    android.view.InputDevice.SOURCE_KEYBOARD);
                android.view.KeyEvent up = android.view.KeyEvent.changeAction(down, android.view.KeyEvent.ACTION_UP);
                ic.sendKeyEvent(down);
                ic.sendKeyEvent(up);
            }
        }
    }

    private void updateClipboardButton() {
        if (clipBtn == null) return;
        if (clipboardHistory.isEmpty()) {
            clipBtn.setText("\uD83D\uDCCB [0/0] \u0411\u0443\u0444\u0435\u0440 \u043f\u0443\u0441\u0442");
        } else {
            String text = clipboardHistory.get(currentClipIndex);
            int total = clipboardHistory.size();
            int start = Math.min(clipTextOffset, text.length());
            int end = Math.min(start + CLIP_CHARS_PER_PAGE, text.length());
            String displayText = text.substring(start, end);
            if (end < text.length()) displayText += "...";
            clipBtn.setText("\uD83D\uDCCB [" + (currentClipIndex + 1) + "/" + total + "] " + displayText);
        }
    }

    private void insertClipboard() {
        if (!clipboardHistory.isEmpty()) {
            commitText(clipboardHistory.get(currentClipIndex));
        }
    }

    private void copySelection() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        
        // Получаем выделенный текст
        CharSequence selected = ic.getSelectedText(0);
        if (selected == null || selected.toString().isEmpty()) {
            Toast.makeText(this, "Выделите текст для копирования", Toast.LENGTH_SHORT).show();
            return;
        }
        
        String text = selected.toString();
        
        // Копируем в системный буфер
        ClipData clip = ClipData.newPlainText("TerminalIME", text);
        if (clipboardManager != null) {
            clipboardManager.setPrimaryClip(clip);
            addToHistory(text);
            Toast.makeText(this, "Скопировано: " + text.substring(0, Math.min(20, text.length())) + (text.length() > 20 ? "..." : ""), Toast.LENGTH_SHORT).show();
        }
    }

    private void pasteClipboard() {
        if (clipboardManager == null || !clipboardManager.hasPrimaryClip()) {
            Toast.makeText(this, "Буфер обмена пуст", Toast.LENGTH_SHORT).show();
            return;
        }
        
        ClipData clip = clipboardManager.getPrimaryClip();
        if (clip != null && clip.getItemCount() > 0) {
            CharSequence text = clip.getItemAt(0).getText();
            if (text != null && !text.toString().isEmpty()) {
                commitText(text.toString());
            } else {
                Toast.makeText(this, "Нечего вставить", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void cutSelection() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        
        // Получаем выделенный текст
        CharSequence selected = ic.getSelectedText(0);
        if (selected == null || selected.toString().isEmpty()) {
            Toast.makeText(this, "Выделите текст для вырезания", Toast.LENGTH_SHORT).show();
            return;
        }
        
        String text = selected.toString();
        
        // Копируем в буфер
        ClipData clip = ClipData.newPlainText("TerminalIME", text);
        if (clipboardManager != null) {
            clipboardManager.setPrimaryClip(clip);
            addToHistory(text);
        }
        
        // Удаляем выделенный текст (отправляем Backspace)
        int length = text.length();
        for (int i = 0; i < length; i++) {
            ic.sendKeyEvent(new android.view.KeyEvent(
                android.os.SystemClock.uptimeMillis(),
                android.os.SystemClock.uptimeMillis(),
                android.view.KeyEvent.ACTION_DOWN,
                android.view.KeyEvent.KEYCODE_DEL, 0, 0,
                android.view.KeyCharacterMap.VIRTUAL_KEYBOARD, 0,
                android.view.KeyCharacterMap.VIRTUAL_KEYBOARD
            ));
            ic.sendKeyEvent(new android.view.KeyEvent(
                android.os.SystemClock.uptimeMillis(),
                android.os.SystemClock.uptimeMillis(),
                android.view.KeyEvent.ACTION_UP,
                android.view.KeyEvent.KEYCODE_DEL, 0, 0,
                android.view.KeyCharacterMap.VIRTUAL_KEYBOARD, 0,
                android.view.KeyCharacterMap.VIRTUAL_KEYBOARD
            ));
        }
        
        Toast.makeText(this, "Вырезано: " + text.substring(0, Math.min(20, text.length())) + (text.length() > 20 ? "..." : ""), Toast.LENGTH_SHORT).show();
    }

    private void showClipboardPopup() {
        if (clipboardHistory.isEmpty()) return;
        String text = clipboardHistory.get(currentClipIndex);
        if (keyPreviewText != null && keyPreviewPopup != null) {
            keyPreviewText.setText(text);
            keyPreviewText.setGravity(Gravity.TOP | Gravity.LEFT);
            keyPreviewText.setPadding(20, 20, 20, 20);
            int popupHeight = keyHeight * 3;
            int popupWidth = keyboardView.getWidth() - 40;
            if (popupWidth < 200) popupWidth = keyboardView.getWidth();
            keyPreviewPopup.setWidth(popupWidth);
            keyPreviewPopup.setHeight(popupHeight);
            keyPreviewPopup.showAsDropDown(clipBtn, 20, -popupHeight - 10);
        }
    }

    private void attachRepeat(Button btn, final String key) {
        btn.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        updateButtonColor(v, Color.parseColor("#89b4fa"));
                        showKeyPreview(v, resolveText(key));
                        vibrate();
                        stopRepeat();
                        if (key.equals("\u232b")) {
                            repeatText = "\u232b";
                            deleteChar();
                        } else {
                            repeatText = resolveText(key);
                            sendKeyWithOptionalCtrl(repeatText);
                            if (shiftActive && !capsLock && isLetter(key)) {
                                shiftActive = false;
                                pendingRebuild = true;
                            }
                        }
                        final String finalRepeatText = repeatText;
                        repeatRunnable = new Runnable() {
                            @Override
                            public void run() {
                                if (finalRepeatText.equals("\u232b")) {
                                    deleteChar();
                                } else {
                                    commitText(finalRepeatText);
                                }
                                vibrate();
                                handler.postDelayed(this, REPEAT_INTERVAL);
                            }
                        };
                        handler.postDelayed(repeatRunnable, REPEAT_START_DELAY);
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        updateButtonColor(v, Color.parseColor("#45475a"));
                        hideKeyPreview();
                        stopRepeat();
                        if (pendingRebuild) {
                            pendingRebuild = false;
                            buildKeyboard();
                        }
                        return true;
                }
                return false;
            }
        });
    }

    private void stopRepeat() {
        if (repeatRunnable != null) {
            handler.removeCallbacks(repeatRunnable);
        }
    }

    private void deleteChar() {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) sendBackspaceKey();
    }

    private boolean isLetter(String key) {
        return key.length() == 1 && Character.isLetter(key.charAt(0));
    }

    private String resolveText(String key) {
        if (!symMode && (shiftActive || capsLock) && isLetter(key)) {
            return key.toUpperCase();
        }
        return key;
    }

    private LinearLayout.LayoutParams createLp(int weight, int height) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, height, weight);
        lp.setMargins(gapSizeH, gapSizeV, gapSizeH, gapSizeV);
        return lp;
    }

    
    private void updateButtonColor(View v, int color) {
        android.graphics.drawable.Drawable bg = v.getBackground();
        if (bg instanceof android.graphics.drawable.GradientDrawable) {
            ((android.graphics.drawable.GradientDrawable) bg).setColor(color);
        } else {
            updateButtonColor(v, color); // Fallback
        }
    }

    private Button createStyledButton(String text, int height, int bgColor) {
        Button btn = new Button(this);
        String displayText = text;
        if (!symMode && (shiftActive || capsLock) && isLetter(text)) {
            displayText = text.toUpperCase();
        }
        btn.setText(displayText);
        btn.setTextColor(Color.parseColor("#cdd6f4"));
        btn.setTextSize(fontSize);
        btn.setTypeface(Typeface.MONOSPACE);
        btn.setAllCaps(false);
        btn.setPadding(0, 0, 0, 0);
        btn.setMinHeight(0); // СНИМАЕМ системное ограничение минимальной высоты
        btn.setMinimumHeight(0);
        btn.setIncludeFontPadding(false); // Убирает системный отступ снизу
        btn.setGravity(Gravity.CENTER); // Идеальное центрирование текста и иконок
        btn.setMinWidth(0);
        btn.setMinimumWidth(0);
        btn.setStateListAnimator(null);
        
        // Определяем тип рамки: темная для функциональных, светлая для остальных
        boolean isFunctional = FUNCTIONAL_KEYS.contains(text);
        String strokeColor = isFunctional ? "#585b70" : "#89b4fa";
        int strokeWidth = isFunctional ? 2 : 3;
        
        // Создаём GradientDrawable с закруглёнными углами и рамкой
        android.graphics.drawable.GradientDrawable drawable = new android.graphics.drawable.GradientDrawable();
        drawable.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        drawable.setCornerRadius(cornerRadius);
        drawable.setColor(bgColor);
        drawable.setStroke(strokeWidth, Color.parseColor(strokeColor));
        
        btn.setBackground(drawable);
        return btn;
    }

    private void switchLanguage() {
        lang = lang.equals("en") ? "ru" : "en";
        prefs.edit().putString("default_lang", lang).apply();
        buildKeyboard();
    }

    private void handleTopKey(String key) {
        switch (key) {
            case "Esc": sendKeyEvent(111); break;
            case "Tab": sendKeyEvent(61); break;
            case "\u25C0": sendKeyEvent(21); break;
            case "\u25BC": sendKeyEvent(20); break;
            case "\u25B2": sendKeyEvent(19); break;
            case "\u25B6": sendKeyEvent(22); break;
            case "SYM": symMode = true; buildKeyboard(); break;
            case "ABC": symMode = false; buildKeyboard(); break;
            case "RU":
            case "EN": switchLanguage(); break;
        }
    }

    private void toggleVoiceInput() {
        if (recognizing) {
            stopVoice();
            return;
        }
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "TerminalIME: \u043d\u0435\u0442 \u0434\u043e\u0441\u0442\u0443\u043f\u0430 \u043a \u043c\u0438\u043a\u0440\u043e\u0444\u043e\u043d\u0443", Toast.LENGTH_LONG).show();
            Intent i = new Intent(this, SettingsActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            i.putExtra("request_mic", true);
            startActivity(i);
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "\u0420\u0430\u0441\u043f\u043e\u0437\u043d\u0430\u0432\u0430\u043d\u0438\u0435 \u0440\u0435\u0447\u0438 \u043d\u0435\u0434\u043e\u0441\u0442\u0443\u043f\u043d\u043e", Toast.LENGTH_LONG).show();
            return;
        }
        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) { recognizing = true; if (micBtn != null) micBtn.setBackgroundColor(Color.parseColor("#f9e2af")); }
            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float rmsdB) {}
            @Override public void onBufferReceived(byte[] buffer) {}
            @Override public void onEndOfSpeech() {}
            @Override public void onError(int error) { stopVoice(); }
            @Override public void onResults(Bundle results) {
                ArrayList<String> res = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (res != null && !res.isEmpty()) commitText(res.get(0));
                stopVoice();
            }
            @Override public void onPartialResults(Bundle partialResults) {}
            @Override public void onEvent(int eventType, Bundle params) {}
        });
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang.equals("ru") ? "ru-RU" : "en-US");
        recognizer.startListening(intent);
    }

    private void stopVoice() {
        recognizing = false;
        if (recognizer != null) {
            recognizer.stopListening();
            recognizer.destroy();
            recognizer = null;
        }
        if (micBtn != null) micBtn.setBackgroundColor(Color.parseColor("#45475a"));
    }

    private void sendKeyEvent(int keyCode) {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            ic.sendKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, keyCode));
            ic.sendKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, keyCode));
        }
    }

    private void commitText(String text) {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) ic.commitText(text, 1);
    }

    @Override
    public void onDestroy() {
        stopVoice();
        super.onDestroy();
    }


    private boolean isLongPressKey(String first) {
        if (first.equals("@clipboard")) return true;
        if (first.equals("@mic") || first.equals("@space") || first.equals("@enter") || 
            first.equals("@back") || first.equals("@sym") || first.equals("@lang") ||
            first.equals("@copy") || first.equals("@paste") || first.equals("@cut")) return true;
        if (first.equals("Esc") || first.equals("Tab") || first.equals("@shift") || first.equals("Ctrl")) return true;
        return false;
    }

    private List<List<String>> getMergedRows(boolean isSym, List<List<String>> mainRows, List<List<String>> symRows) {
        if (!isSym || symRows == null || symRows.isEmpty()) {
            return mainRows;
        }
        
        List<List<String>> result = new java.util.ArrayList<>();
        int symIndex = 0;
        
        for (List<String> row : mainRows) {
            if (row == null || row.isEmpty()) {
                result.add(row);
                continue;
            }
            
            // Если ряд фиксированный (цифры, топ-бар, пробел и т.д.), оставляем как есть
            if (isFixedRow(row)) {
                result.add(row);
                continue;
            }
            
            // Это заменяемый ряд (буквы или промежуточные символы)
            if (row.contains("@shift")) {
                List<String> newRow = new java.util.ArrayList<>();
                newRow.add("@shift");
                if (symIndex < symRows.size()) {
                    newRow.addAll(symRows.get(symIndex));
                    symIndex++;
                }
                if (row.contains("@back")) {
                    newRow.add("@back");
                }
                result.add(newRow);
            } else {
                if (symIndex < symRows.size()) {
                    result.add(symRows.get(symIndex));
                    symIndex++;
                } else {
                    result.add(row); // Если sym_rows закончились, оставляем оригинал
                }
            }
        }
        
        return result;
    }

    private boolean isFixedRow(List<String> row) {
        if (row == null || row.isEmpty()) return true;
        String first = row.get(0);
        if (first == null) return true;
        if (first.equals("@clipboard")) return true;
        if (first.equals("Esc") || first.equals("Tab") || first.equals("@sym") || first.equals("@lang")) return true;
        if (first.length() == 1 && Character.isDigit(first.charAt(0))) return true;
        if (first.equals("@mic") || first.equals("@space") || first.equals("@enter")) return true;
        if (first.equals("◀") || first.equals("▼") || first.equals("▲") || first.equals("▶")) return true;
        return false;
    }

    private void copyText() {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            CharSequence selected = ic.getSelectedText(0);
            if (selected != null && selected.length() > 0) {
                clipboardManager.setPrimaryClip(ClipData.newPlainText("selected", selected));
                addToHistory(selected.toString());
            } else {
                // Умное копирование: берем слово под курсором, если ничего не выделено
                CharSequence before = ic.getTextBeforeCursor(50, 0);
                CharSequence after = ic.getTextAfterCursor(50, 0);
                if (before != null && after != null) {
                    String word = extractWord(before.toString(), after.toString());
                    if (!word.isEmpty()) {
                        clipboardManager.setPrimaryClip(ClipData.newPlainText("word", word));
                        addToHistory(word);
                    }
                }
            }
        }
    }

    private String extractWord(String before, String after) {
        String[] bParts = before.trim().split("\\s+");
        String[] aParts = after.trim().split("\\s+");
        String left = bParts.length > 0 ? bParts[bParts.length - 1] : "";
        String right = aParts.length > 0 ? aParts[0] : "";
        return (left + right).replaceAll("[^a-zA-Z0-9а-яА-ЯёЁ_-]", "");
    }

    private void pasteText() {
        if (clipboardManager != null && clipboardManager.hasPrimaryClip()) {
            ClipData clip = clipboardManager.getPrimaryClip();
            if (clip != null && clip.getItemCount() > 0) {
                CharSequence text = clip.getItemAt(0).getText();
                if (text != null) {
                    commitText(text.toString());
                    addToHistory(text.toString());
                }
            }
        }
    }

    private void cutText() {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            CharSequence selected = ic.getSelectedText(0);
            if (selected != null && selected.length() > 0) {
                clipboardManager.setPrimaryClip(ClipData.newPlainText("cut", selected));
                addToHistory(selected.toString());
                ic.commitText("", 1);
            }
        }
    }

    private void showEmojiPanel(View anchor) {
        if (emojiPopup != null && emojiPopup.isShowing()) {
            emojiPopup.dismiss();
            return;
        }
        LinearLayout emojiLayout = new LinearLayout(this);
        emojiLayout.setOrientation(LinearLayout.VERTICAL);
        emojiLayout.setBackgroundColor(Color.parseColor("#1e1e2e"));
        emojiLayout.setPadding(10, 10, 10, 10);

        String[] emojis = {"😀","😃","😄","😁","😆","😅","🤣","😂","🙂","🙃","😉","😊","😇","🥰","😍","🤩","👍","👎","👊","❤️","🔥","✅","❌","⭐","🚀","💡","⚠️","📌","📋"};
        LinearLayout row = null;
        for (int i = 0; i < emojis.length; i++) {
            if (i % 8 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER);
                emojiLayout.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            final String emoji = emojis[i];
            Button btn = new Button(this);
            btn.setText(emoji);
            btn.setTextSize(22);
            btn.setBackgroundColor(Color.TRANSPARENT);
            btn.setTextColor(Color.parseColor("#cdd6f4"));
            btn.setOnClickListener(v -> { commitText(emoji); vibrate(); });
            row.addView(btn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        Button closeBtn = new Button(this);
        closeBtn.setText("Закрыть");
        closeBtn.setBackgroundColor(Color.parseColor("#45475a"));
        closeBtn.setTextColor(Color.parseColor("#cdd6f4"));
        closeBtn.setAllCaps(false);
        closeBtn.setOnClickListener(v -> { if (emojiPopup != null) emojiPopup.dismiss(); });
        emojiLayout.addView(closeBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        emojiPopup = new PopupWindow(emojiLayout, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        emojiPopup.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.parseColor("#1e1e2e")));
        emojiPopup.showAtLocation(anchor, Gravity.BOTTOM, 0, 0);
    }
}
