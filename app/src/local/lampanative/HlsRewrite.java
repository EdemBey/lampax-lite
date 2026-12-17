package local.lampanative;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The pure part of PlayProxy: a playlist's URIs rewritten to point at the proxy. Knows nothing of Alloha's state. */
final class HlsRewrite {
    private HlsRewrite() {}

    /**
     * The playlist with every URI pointing at this proxy: a segment carries the second it starts at (the sum of the
     * #EXTINF above it), an init map, a key or another playlist does not.
     */
    static String rewrite(String text, String key) {
        return new String(bytes(text, key), StandardCharsets.UTF_8);
    }

    // The same, straight to UTF-8 and line by line: a film's playlist runs to megabytes, and Android 6's 48 MB heap ran
    // out holding it split, in a StringBuilder, as a String and as bytes at once (a 173-minute film at 720p, 2026-12-08).
    static byte[] bytes(String text, String key) {
        return bytes(text, key, UnaryOperator.identity());
    }

    // each: what the line becomes first (Alloha makes its URIs absolute), in the same pass: a second copy of a film's
    // playlist as a String was the next OOM on Android 6 (The Odyssey at 720p, 2026-12-08).
    static byte[] bytes(String text, String key, UnaryOperator<String> each) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(text.length() + text.length() / 2);
        double at = 0;         // the second of the episode the next segment starts at
        double duration = -1;  // of the #EXTINF above it, -1 when there is none
        boolean variant = false; // the URI under an #EXT-X-STREAM-INF is a playlist, not a segment
        for (int from = 0, end; from < text.length(); from = end + 1) {
            end = text.indexOf('\n', from);
            if (end < 0) end = text.length();
            String line = text.substring(from, end).trim();
            if (line.isEmpty()) continue;
            line = each.apply(line);
            String put;
            if (line.startsWith("#EXTINF:")) {
                duration = seconds(line);
                put = line;
            } else if (line.startsWith("#")) {
                variant = line.startsWith("#EXT-X-STREAM-INF");
                put = tags(line, key);
            } else {
                put = proxied(line, key, variant || duration < 0 ? -1 : (int) Math.floor(at));
                if (!variant && duration > 0) at += duration;
                duration = -1;
                variant = false;
            }
            byte[] b = put.getBytes(StandardCharsets.UTF_8);
            out.write(b, 0, b.length);
            out.write('\n');
        }
        return out.toByteArray();
    }

    // #EXTINF:6.006, -> 6.006; a line that names no number counts as nothing.
    private static double seconds(String line) {
        int comma = line.indexOf(',');
        try {
            return Double.parseDouble((comma < 0 ? line.substring(8) : line.substring(8, comma)).trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // URI="..." inside a tag (EXT-X-MAP, EXT-X-KEY, EXT-X-MEDIA): a file of the episode, but never a segment.
    private static final Pattern ATTRIBUTE = Pattern.compile("URI=\"([^\"]*)\"");

    private static String tags(String line, String key) {
        Matcher m = ATTRIBUTE.matcher(line);
        StringBuffer b = new StringBuffer(line.length() + 64); // appendReplacement takes a StringBuilder only from API 34
        while (m.find()) {
            m.appendReplacement(b, Matcher.quoteReplacement("URI=\"" + proxied(m.group(1), key, -1) + "\""));
        }
        m.appendTail(b);
        return b.toString();
    }

    private static String proxied(String uri, String key, int t) {
        if (uri.isEmpty()) return uri;
        return "/seg?u=" + encode(uri) + "&k=" + encode(key) + (t < 0 ? "" : "&t=" + t);
    }

    // PlayProxy's plain relay (Android 4 and 5's players): https://host/path as <base>/v/host/path, so that a playlist's
    // relative addresses come back here by themselves. Anything else (http, magnet, our own) stays as it is.
    static String relay(String url, String base) {
        return url.startsWith("https://") ? base + "/v/" + url.substring(8) : url;
    }

    // ...and back: the address behind a relay request's target
    static String behind(String target) {
        return "https://" + target.substring(3);
    }

    // A playlist read at url, its absolute and root addresses sent to the relay: HLS, or DASH (dash) as plain text.
    static byte[] relayed(String text, String url, String base, boolean dash) {
        if (dash) return text.replace("https://", base + "/v/").getBytes(StandardCharsets.UTF_8);
        int path = url.indexOf('/', 8);
        String host = path < 0 ? url : url.substring(0, path);
        ByteArrayOutputStream out = new ByteArrayOutputStream(text.length() + text.length() / 4); // line by line, as bytes()
        for (int from = 0, end; from < text.length(); from = end + 1) {
            end = text.indexOf('\n', from);
            if (end < 0) end = text.length();
            String line = text.substring(from, end).trim();
            if (line.startsWith("#")) {
                Matcher m = ATTRIBUTE.matcher(line);
                StringBuffer b = new StringBuffer(line.length() + 64);
                while (m.find()) m.appendReplacement(b, Matcher.quoteReplacement("URI=\"" + rooted(m.group(1), host, base) + "\""));
                line = m.appendTail(b).toString();
            } else {
                line = rooted(line, host, base);
            }
            byte[] b = line.getBytes(StandardCharsets.UTF_8);
            out.write(b, 0, b.length);
            out.write('\n');
        }
        return out.toByteArray();
    }

    private static String rooted(String uri, String host, String base) {
        return relay(uri.startsWith("//") ? "https:" + uri : uri.startsWith("/") ? host + uri : uri, base);
    }

    // encodeURIComponent: a space is %20, not a plus (a '+' in a signed url is its own).
    static String encode(String s) {
        return Url.enc(s).replace("+", "%20");
    }
}
