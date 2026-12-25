// The unit tests on a connected Android, run by tools/device-test.sh: what the host JVM cannot show (4.4's regex, JSON).
import java.lang.reflect.*;
import java.util.*;
public class DeviceTests {
    public static void main(String[] args) throws Exception {
        boolean assertsOn = false;
        assert assertsOn = true;
        if (!assertsOn) throw new IllegalStateException("built without asserts: every test would pass");
        int run = 0, failed = 0;
        for (String name : args) try {
            Class<?> c = Class.forName(name);
            Constructor<?> make = c.getDeclaredConstructor();
            make.setAccessible(true);
            Method[] ms = c.getDeclaredMethods();
            Arrays.sort(ms, (x, y) -> x.getName().compareTo(y.getName()));
            for (Method m : ms) {
                if (!m.getName().startsWith("test")) continue;
                run++;
                m.setAccessible(true);
                try { m.invoke(make.newInstance()); }
                catch (Throwable e) {
                    failed++;
                    Throwable t = e instanceof InvocationTargetException ? e.getCause() : e;
                    StackTraceElement[] at = t.getStackTrace();
                    System.out.println("FAIL " + name + "." + m.getName() + ": " + t + (at.length > 0 ? " at " + at[0] : ""));
                }
            }
        } catch (Throwable t) { // a class that does not load is a failure, not a skip
            failed++;
            System.out.println("FAIL " + name + ": " + t);
        }
        System.out.println(run == 0 ? "no tests ran" : run + " tests, " + failed + " failed");
    }
}
