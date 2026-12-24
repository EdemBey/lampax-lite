package local.lampanative;

import android.annotation.SuppressLint;
import android.app.Application;
import android.content.Context;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Android 4 (Dalvik) loads only classes.dex. The KitKat APK (app/build.sh KITKAT=1) carries the desugared Java library
 * as classes2.dex, which d8 won't merge into the app's: this puts it on the class path before any screen loads, as
 * androidx.multidex does on Android 4.4. Plain Java only (no lambdas, streams or java.time): it runs before the library
 * is there. From Android 5 the runtime loads every classesN.dex itself and this does nothing.
 */
public class App extends Application {
    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        if (android.os.Build.VERSION.SDK_INT >= 21) return;
        try {
            install(base);
        } catch (Exception e) {
            throw new RuntimeException("classes2.dex not loaded", e);
        }
    }

    // The APK's classes2.dex, copied once per APK as classes.dex in a zip (what Dalvik's DexFile opens), then added after
    // the app's own entries of the class loader's DexPathList (Android 4.4's makeDexElements(files, odexDir, errors)).
    @SuppressLint({"DiscouragedPrivateApi", "PrivateApi", "SoonBlockedPrivateApi", "BlockedPrivateApi"})
    private static void install(Context c) throws Exception {
        File apk = new File(c.getApplicationInfo().sourceDir);
        File dir = c.getDir("secondary-dexes", Context.MODE_PRIVATE);
        File zip = new File(dir, "classes2-" + apk.lastModified() + "-" + apk.length() + ".zip");
        if (!zip.isFile()) {
            File[] old = dir.listFiles();
            if (old != null) for (File f : old) f.delete(); // an earlier APK's
            File part = new File(dir, "part");
            try (ZipFile in = new ZipFile(apk); FileOutputStream file = new FileOutputStream(part);
                    ZipOutputStream out = new ZipOutputStream(file)) {
                ZipEntry e = in.getEntry("classes2.dex");
                if (e == null) return; // an APK with one dex: nothing to add
                out.putNextEntry(new ZipEntry("classes.dex"));
                try (InputStream s = in.getInputStream(e)) {
                    byte[] b = new byte[16384];
                    for (int n; (n = s.read(b)) > 0; ) out.write(b, 0, n);
                }
                out.closeEntry();
                out.finish();
                file.getFD().sync(); // a truncated zip under the final name would fail every start
            }
            if (!part.renameTo(zip)) throw new IOException("can't rename " + part);
        }
        ClassLoader loader = c.getClassLoader();
        Object pathList = field(loader, "pathList").get(loader);
        Method make = pathList.getClass().getDeclaredMethod("makeDexElements", ArrayList.class, File.class, ArrayList.class);
        make.setAccessible(true);
        ArrayList<File> files = new ArrayList<>();
        files.add(zip);
        ArrayList<IOException> errors = new ArrayList<>();
        Object[] added = (Object[]) make.invoke(pathList, files, c.getDir("secondary-odex", Context.MODE_PRIVATE), errors);
        if (!errors.isEmpty()) throw errors.get(0);
        Field elements = field(pathList, "dexElements");
        Object[] was = (Object[]) elements.get(pathList);
        Object[] all = (Object[]) Array.newInstance(was.getClass().getComponentType(), was.length + added.length);
        System.arraycopy(was, 0, all, 0, was.length);
        System.arraycopy(added, 0, all, was.length, added.length);
        elements.set(pathList, all);
    }

    private static Field field(Object o, String name) throws NoSuchFieldException {
        for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) {
            try {
                Field f = k.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                // a parent's, then
            }
        }
        throw new NoSuchFieldException(name);
    }
}
