package android.widget;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;

public class Button extends View {
    public Button(Context context) { super(context); }
    public Button(Context context, AttributeSet attrs) { super(context, attrs); }

    public void setText(CharSequence text) {}
    public String getText() { return ""; }
    public void setOnClickListener(OnClickListener l) {}

    public interface OnClickListener {
        void onClick(android.view.View v);
    }
}
