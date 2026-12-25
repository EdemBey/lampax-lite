package local.lampanative;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

/** JSON compared as values, for tests that also run on the device (tools/device-test.sh): Android 4.4's org.json keeps
 *  no key order, escapes "/", and has no similar() or keySet(). */
final class Same {
    static boolean json(Object a, Object b) throws org.json.JSONException {
        return tree(parse(a), parse(b));
    }

    static List<String> keys(JSONObject o) {
        List<String> out = new ArrayList<>();
        for (Iterator<?> i = o.keys(); i.hasNext(); ) out.add((String) i.next());
        return out;
    }

    private static Object parse(Object o) throws org.json.JSONException {
        if (!(o instanceof String s)) return o;
        JSONTokener t = new JSONTokener(s);
        Object v = t.nextValue();
        if (t.nextClean() != 0) throw new org.json.JSONException("text after the JSON: " + s);
        return v;
    }

    private static boolean tree(Object a, Object b) throws org.json.JSONException {
        if (a instanceof JSONObject x && b instanceof JSONObject y) {
            if (x.length() != y.length()) return false;
            for (String k : keys(x)) if (!y.has(k) || !tree(x.get(k), y.get(k))) return false;
            return true;
        }
        if (a instanceof JSONArray x && b instanceof JSONArray y) {
            if (x.length() != y.length()) return false;
            for (int i = 0; i < x.length(); i++) if (!tree(x.get(i), y.get(i))) return false;
            return true;
        }
        return a instanceof Number x && b instanceof Number y ? x.doubleValue() == y.doubleValue() : a.equals(b);
    }
}
