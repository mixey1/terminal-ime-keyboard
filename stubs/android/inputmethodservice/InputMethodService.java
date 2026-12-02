package android.inputmethodservice;

import android.view.View;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.content.Context;
import android.content.Intent;

public abstract class InputMethodService extends Context {
    public View getView() { return null; }
    public void onCreate() {}
    @Override public void startActivity(Intent intent) {}
    @Override public java.lang.Object getSystemService(String name) { return null; }
    public void onDestroy() {}

    public void onStartInput(EditorInfo attr, boolean restarting) {}
    public void onStartInputView(EditorInfo attr, boolean restarting) {}
    public void onFinishInput() {}
    public void onEvaluateFullscreenMode() {}
    public boolean onEvaluateRequestSoftKeyboard() { return true; }
    public int getCurrentInputExtras(int flags) { return 0; }
    public void onInitializeInterface() {}
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {}

    public boolean onKeyShortcut(int keyCode, KeyEvent event) { return false; }
    public void onUpdateEditingView() {}
    public void onUpdateSelection(int oldSelPtr, int incNewSelPtr, int start, int end, int optCursorPos) {}
    public void onDisplayCompletions(android.view.inputmethod.CompletionInfo[] completions) {}
    public void onRestartInput(EditorInfo attr) {}
    public void setEnableSoftInputEnabled(boolean enabled) {}
    public boolean isOnScreenCallingEnabled() { return false; }
    public void showImeFromWindow() {}
    public void hideSelf(int reason) {}
    public EditorInfo getCurrentInputEditorInfo() { return new EditorInfo(); }
    public android.os.IBinder getCurrentInputConnectionToken() { return null; }
    public InputConnection getCurrentInputConnection() { return null; }
    public void performButtonAction(int editor_action, int meta_state) {}
    public void toggleSoftInput(int flags, int resultFlags) {}
    public void windowGainedFocus() {}
    public void windowLostFocus() {}
}
