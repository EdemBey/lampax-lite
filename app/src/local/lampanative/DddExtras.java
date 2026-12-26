package local.lampanative;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

/**
 * What the online plugin hands DDD besides the link, as it builds it (online_mod.js buildQualityList, attachQualityHeader):
 * the quality list as the X-DDD-Quality header's JSON. No android.*: tested on the Mac (DddExtrasTest).
 */
final class DddExtras {
    private DddExtras() {}

    // The players' packages: DDD Player Plus (the owner's fork, its own package since v1.12.1, 4PDA's rule for forks),
    // then DDD. Both keep DDD's Intent API (its extras' names, top.rootu.dddplayer.start_uri) and class names.
    static final String PLUS = "io.github.edembey.dddplayer", DDD = "top.rootu.dddplayer";

    static boolean ddd(String pkg) {
        return PLUS.equals(pkg) || DDD.equals(pkg);
    }

    // The stream's headers for this player: DDD's own X-DDD- ones only to DDD. Another sends them on to the CDN, which
    // answers 431 to the kilobytes of a season's links.
    static Map<String, String> headers(String pkg, Map<String, String> all) {
        if (ddd(pkg)) return all;
        Map<String, String> out = new LinkedHashMap<>(all);
        out.keySet().removeIf(k -> k.startsWith("X-DDD-"));
        return out;
    }

    // Every app that opens the video (found: Android's order, an app once per activity), Plus and DDD first.
    static List<String> players(List<String> found) {
        List<String> out = new ArrayList<>();
        for (String p : new String[] {PLUS, DDD}) if (found.contains(p)) out.add(p);
        for (String p : found) if (!out.contains(p)) out.add(p);
        return out;
    }

    static final String QUALITY = "X-DDD-Quality";

    // [{"name","url"}] of the usable (http) links once each, "Auto" first when the link played is none of them (DDD
    // names the playing quality by its url); null for fewer than two: nothing to switch between.
    static String qualityJson(List<Online.Track> qualities, String current) {
        List<Online.Track> list = new ArrayList<>();
        for (Online.Track t : qualities) {
            String url = url(t.url());
            if (url.isEmpty() || list.stream().anyMatch(x -> x.url().equals(url))) continue;
            String label = t.label() == null ? "" : t.label().replace("​", "");
            list.add(new Online.Track(label.isEmpty() ? "Quality" : label, url));
        }
        String now = url(current);
        if (list.isEmpty()) return null;
        if (!now.isEmpty() && list.stream().noneMatch(x -> x.url().equals(now))) list.add(0, new Online.Track("Auto", now));
        if (list.size() < 2) return null;
        JSONArray a = new JSONArray();
        try {
            for (Online.Track t : list) a.put(new JSONObject().put("name", t.label()).put("url", t.url()));
        } catch (JSONException e) {
            throw new AssertionError(e); // strings only
        }
        return a.toString();
    }

    // DDD sends its X-DDD-* headers through okhttp, which refuses a non-ASCII value and fails the stream ("Рус. Дублированный"
    // in X-DDD-Audio, seen on the TV 2026-12-10): JSON's \\uXXXX escape keeps the same text in ASCII.
    static String ascii(String json) {
        StringBuilder b = new StringBuilder(json.length());
        for (char c : json.toCharArray()) {
            if (c < 0x80) b.append(c);
            else b.append(String.format("\\u%04x", (int) c));
        }
        return b.toString();
    }

    private static String url(String u) {
        if (u == null) return "";
        u = u.trim();
        return u.startsWith("//") ? "https:" + u : u.startsWith("http") ? u : "";
    }

    static final String IDS = "X-DDD-Ids";

    // The headers with each item's TMDB number for DDD's "Find subtitles", by index as DDD gets the items.
    // card: Timeline.card ("tv_1396", "movie_603"); a series' item with no episode number is left out.
    // shortcut: the app's numbers, not TMDB's: a renumbered or split season (Film.fromOne, lampaPart) finds no subtitles;
    // convert them (WatchPlace.tmdb) if that is met.
    static Map<String, String> withIds(Map<String, String> headers, Timeline.Playing p) {
        int cut = p.card().lastIndexOf('_');
        String type = p.card().substring(0, Math.max(cut, 0));
        if (!type.equals("tv") && !type.equals("movie")) return headers;
        JSONObject all = new JSONObject();
        try {
            int id = Integer.parseInt(p.card().substring(cut + 1));
            if (id <= 0) return headers;
            int count = Math.max(1, p.playlist().size());
            for (int i = 0; i < count; i++) {
                boolean list = p.playlist().size() > 1;
                int season = list ? p.playlist().get(i).season() : p.season();
                int episode = list ? p.playlist().get(i).episode() : p.episode();
                JSONObject o = new JSONObject().put("tmdb", id).put("type", type);
                if (type.equals("tv")) {
                    if (episode <= 0) continue;
                    o.put("season", season).put("episode", episode);
                }
                all.put(String.valueOf(i), o);
            }
        } catch (JSONException e) {
            throw new AssertionError(e); // strings and numbers only
        }
        String json = all.toString();
        // a DDD that does not know the header sends it on with every video request: a huge playlist goes without it
        if (all.length() == 0 || json.length() >= 4000) return headers;
        Map<String, String> h = new LinkedHashMap<>(headers);
        h.put(IDS, json);
        return h;
    }

    // The link's headers with the quality list added (DDD strips it before asking the server).
    static Map<String, String> withQuality(Map<String, String> headers, String json) {
        if (json == null) return headers;
        Map<String, String> h = new LinkedHashMap<>(headers);
        h.put(QUALITY, json);
        return h;
    }

    /** One item of what DDD plays: its link, quality menu, resume ms (0 none), player key ("" none), skip entry ("" none),
     *  X-DDD-Audio entry ("" none). */
    record Item(String url, List<Online.Track> qualities, long positionMs, String key, String segments, String audio) {}

    static final String SOURCES = "X-DDD-Quality-Sources", KEYS = "X-DDD-Item-Keys", POSITIONS = "X-DDD-Positions",
        SEGMENTS = "X-DDD-Segments", AUDIO = "X-DDD-Audio", VOICEOVER = "X-DDD-Voiceover-Path";

    // The headers startPlayer builds, in the plugin's order: the link's own (the first's), then X-DDD-Quality of the item that
    // starts, X-DDD-Voiceover-Path, X-DDD-Segments by index, and for a playlist (more than one) X-DDD-Quality-Sources, then
    // X-DDD-Item-Keys and X-DDD-Positions (attachResumeData; for one item too). Indexes count the items as DDD gets them.
    static Map<String, String> headers(Map<String, String> base, List<Item> items, int first, String voiceover) {
        Map<String, String> h = new LinkedHashMap<>(base);
        String menu = qualityJson(items.get(first).qualities(), items.get(first).url());
        if (menu != null) h.put(QUALITY, menu);
        if (voiceover != null && !voiceover.isEmpty()) h.put(VOICEOVER, voiceover);
        try {
            JSONObject seg = new JSONObject(), aud = new JSONObject(), src = new JSONObject(), keys = new JSONObject(), pos = new JSONObject();
            for (int i = 0; i < items.size(); i++) {
                Item it = items.get(i);
                if (!it.segments().isEmpty()) {
                    try { // an entry that is not JSON is none for that item
                        Object v = new JSONTokener(it.segments()).nextValue();
                        if (v instanceof JSONObject || v instanceof JSONArray) seg.put(String.valueOf(i), v);
                    } catch (JSONException e) {
                        // skipped
                    }
                }
                if (!it.audio().isEmpty()) { // {names, pick}: the audio track to select (not in the plugin)
                    try {
                        if (new JSONTokener(it.audio()).nextValue() instanceof JSONObject v) aud.put(String.valueOf(i), v);
                    } catch (JSONException e) {
                        // skipped
                    }
                }
                String q = items.size() > 1 ? qualityJson(it.qualities(), it.url()) : null;
                if (q != null) src.put(String.valueOf(i), new JSONArray(q));
                if (!it.key().isEmpty()) keys.put(String.valueOf(i), it.key());
                if (it.positionMs() > 0) pos.put(String.valueOf(i), it.positionMs());
            }
            if (seg.length() > 0) h.put(SEGMENTS, seg.toString());
            if (aud.length() > 0) h.put(AUDIO, ascii(aud.toString()));
            if (src.length() > 0) h.put(SOURCES, src.toString());
            if (keys.length() > 0) h.put(KEYS, keys.toString());
            if (pos.length() > 0) h.put(POSITIONS, pos.toString());
        } catch (JSONException e) {
            throw new AssertionError(e); // strings, numbers and parsed JSON only
        }
        return h;
    }

    // sanitizePlaylist: subtitles of every item past ~200000 characters keep only the item that starts (the intent's ~1 MB).
    static boolean dropsOtherSubs(List<List<Online.Track>> subs) {
        long size = 0;
        for (List<Online.Track> l : subs) for (Online.Track t : l) size += t.label().length() + t.url().length() + 24;
        return size > 200000;
    }
}
