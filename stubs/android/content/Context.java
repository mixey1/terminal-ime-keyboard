package android.content;

import android.util.AttributeSet;
import android.content.pm.ApplicationInfo;
import android.content.res.Resources;
import java.io.File;

public abstract class Context {
    public abstract void startActivity(android.content.Intent intent);
    public abstract java.lang.Object getSystemService(String name);

    public Resources getResources() { return null; }
    public android.content.res.Resources getResourcesInternal() { return null; }
    public File getFilesDir() { return null; }
    public ApplicationInfo getApplicationInfo() { return null; }
    public String getPackageName() { return ""; }

    public static final String INPUT_METHOD_SERVICE = "input_method";
}
