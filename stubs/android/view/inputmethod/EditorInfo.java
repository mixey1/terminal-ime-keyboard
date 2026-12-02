package android.view.inputmethod;

public class EditorInfo {
    public static final int INPUT_TYPE_NONE = 0x00000000;
    public static final int INPUT_TYPE_TEXT = 0x00000001;
    public static final int INPUT_TYPE_CLASS_TEXT = 0x00000001;
    public static final int INPUT_TYPE_CLASS_NUMBER = 0x00000002;
    public static final int TYPE_CLASS_TEXT = 0x00000001;
    public static final int TYPE_CLASS_NUMBER = 0x00000002;
    public static final int TYPE_DATETIME_MASK = 0xff000000;
    public static final int ACTION_UNSPECIFIED = -1;
    public static final int ACTION_NONE = 0;
    public static final int ACTION_SEARCH = 2;
    public static final int ACTION_DONE = 6;
    public static final int ACTION_NEXT = 7;
    public static final int IME_FLAG_NO_EXTRACT_UI = 0x1000000;
    public static final int IME_FLAG_NO_FULLSCREEN = 0x2000000;

    public int inputType;
    public int imeOptions;
    public String packageName;
    public int labelRes;
    public CharSequence hint;
    public String id;
}
