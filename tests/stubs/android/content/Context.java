package android.content;
import android.content.res.Resources; import java.io.File;
public class Context { public File getFilesDir(){ return new File("/tmp"); } public Resources getResources(){ return new Resources(); } }
