package android.view;

import android.util.AttributeSet;

public abstract class View {
    public View(android.content.Context context) {}
    public View(android.content.Context context, AttributeSet attrs) {}

    public void setOnEditorActionListener(OnEditorActionListener l) {}
    public void requestFocus() {}
    public void setInputType(int type) {}
    public void setVisibility(int visibility) {}
    public int getVisibility() { return 0; }
    public boolean isShown() { return false; }
    public void setPadding(int left, int top, int right, int bottom) {}
    public void setLayoutParams(ViewGroup.LayoutParams params) {}
    public interface OnEditorActionListener {
        boolean onEditorAction(android.view.inputmethod.EditorInfo editorInfo, int actionId, KeyEvent event);
    }

    // Layout params
    public static final int MATCH_PARENT = -1;
    public static final int WRAP_CONTENT = -2;

    public static class LayoutParams {
        public int width = -1;
        public int height = -1;
        public int gravity = 0;
        public LayoutParams(int w, int h) { this.width = w; this.height = h; }
        public LayoutParams(int w, int h, int g) { this.width = w; this.height = h; this.gravity = g; }
    }

    // For buttons to accept any LayoutParams subclass
    public void setLayoutParamsAny(Object params) {}
}
