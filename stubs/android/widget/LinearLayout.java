package android.widget;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;

public class LinearLayout extends View {
    public static final int VERTICAL = 0;
    public static final int HORIZONTAL = 1;

    public LinearLayout(Context context) { super(context); }
    public LinearLayout(Context context, AttributeSet attrs) { super(context, attrs); }

    public void setOrientation(int orientation) {}
    public void setPadding(int l, int t, int r, int b) {}
    public int getChildCount() { return 0; }
    public void removeViewAt(int index) {}
    public void addView(View child, LayoutParams params) {}
    public LayoutParams generateLayoutParams(int w, int h) { return new LayoutParams(w, h); }
    public LayoutParams generateLayoutParams(int w, int h, int weight) { return new LayoutParams(w, h, weight); }

    public static class LayoutParams extends ViewGroup.LayoutParams {
        public int weight = 0;
        public LayoutParams(int w, int h) { super(w, h); }
        public LayoutParams(int w, int h, int weight) { super(w, h); this.weight = weight; }
    }
}
