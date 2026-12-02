package android.view.inputmethod;

public interface InputConnection {
    boolean commitText(CharSequence text, int newCursorPosition);
    boolean sendKeyEvent(int keyCode);
    boolean deleteSurroundingText(int beforeLength, int afterLength);
    boolean performEditorAction(int actionCode);
    CharSequence getTextBeforeCursor(int n, int flags);
    boolean setSelection(int start, int end);
}
