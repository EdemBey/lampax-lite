package local.lampanative;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// The mapPlaylist cases of alloha-sign.test.mjs, in the Java rewrite's format: /seg?u=<url>&k=<key>[&t=<second>].
class HlsRewriteTest {
    private static final Pattern SEG = Pattern.compile("/seg\\?u=([^&\"]*)&k=[^&\"]*(?:&t=(\\d+))?");

    // Every proxied URI in order as "file@t" (t absent: "file@-").
    private static List<String> seen(String playlist) {
        List<String> out = new ArrayList<>();
        Matcher m = SEG.matcher(HlsRewrite.rewrite(playlist, "key"));
        while (m.find()) {
            String url = URLDecoder.decode(m.group(1), StandardCharsets.UTF_8);
            out.add(url.substring(url.lastIndexOf('/') + 1) + "@" + (m.group(2) == null ? "-" : m.group(2)));
        }
        return out;
    }

    void testSegmentsStampedWithStartTimeAndNothingElse() {
        String pl = String.join("\n", "#EXTM3U", "#EXT-X-MAP:URI=\"init.mp4\"", "#EXTINF:6.0,", "seg-1.m4s",
            "#EXTINF:4.0,", "seg-2.m4s", "#EXT-X-DISCONTINUITY", "#EXTINF:6.0,", "seg-3.m4s", "stray.m4s", "#EXT-X-ENDLIST");
        List<String> got = seen(pl);
        assert List.of("init.mp4@-", "seg-1.m4s@0", "seg-2.m4s@6", "seg-3.m4s@10", "stray.m4s@-").equals(got) : got;
    }

    void testMasterVariantsGetNoPosition() {
        List<String> got = seen("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\nindex-1.m3u8");
        assert List.of("index-1.m3u8@-").equals(got) : got;
    }

    void testBytesAreTheTextInUtf8() {
        String pl = "#EXTM3U\n#EXTINF:6.0,\r\nseg 1.ts\n\n#EXTINF:4.0,\nсег-2.ts";
        assert new String(HlsRewrite.bytes(pl, "k"), StandardCharsets.UTF_8).equals(HlsRewrite.rewrite(pl, "k"));
        assert HlsRewrite.rewrite(pl, "k").endsWith("&t=6\n") : HlsRewrite.rewrite(pl, "k");
    }

    void testEachLineIsMappedBeforeItIsRewritten() {
        String pl = "#EXTM3U\n#EXTINF:6.0,\r\nseg1.ts\n#EXTINF:4.0,\nseg2.ts";
        String mapped = new String(HlsRewrite.bytes(pl, "k", l -> l.startsWith("#") ? l : "https://cdn/v/" + l), StandardCharsets.UTF_8);
        assert mapped.equals(HlsRewrite.rewrite(pl.replace("seg", "https://cdn/v/seg"), "k")) : mapped;
    }

    void testRelayTakesEveryAbsoluteAddress() {
        String base = "http://127.0.0.1:9", url = "https://cdn.tv/a/b.m3u8?t=1";
        assert HlsRewrite.relay(url, base).equals(base + "/v/cdn.tv/a/b.m3u8?t=1");
        assert HlsRewrite.behind("/v/cdn.tv/a/b.m3u8?t=1").equals(url);
        assert HlsRewrite.relay("http://cdn.tv/a", base).equals("http://cdn.tv/a") && HlsRewrite.relay("magnet:?x", base).equals("magnet:?x");
        String out = new String(HlsRewrite.relayed("#EXTM3U\r\n#EXT-X-KEY:METHOD=AES-128,URI=\"/k.bin\"\n#EXTINF:6,\ns1.ts\n/s2.ts\n"
            + "//x.tv/s3.ts\nhttps://y.tv/s4.ts", url, base, false), StandardCharsets.UTF_8);
        assert out.equals("#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"" + base + "/v/cdn.tv/k.bin\"\n#EXTINF:6,\ns1.ts\n" + base
            + "/v/cdn.tv/s2.ts\n" + base + "/v/x.tv/s3.ts\n" + base + "/v/y.tv/s4.ts\n") : out;
        String mpd = new String(HlsRewrite.relayed("<MPD xmlns=\"urn:mpeg\"><BaseURL>https://y.tv/v/</BaseURL>", url, base, true), StandardCharsets.UTF_8);
        assert mpd.equals("<MPD xmlns=\"urn:mpeg\"><BaseURL>" + base + "/v/y.tv/v/</BaseURL>") : mpd;
    }

    void testKeyUriGetsNoPositionAndTagsStay() {
        String out = HlsRewrite.rewrite("#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"k.bin\"\n#EXTINF:6.006,\ns.ts\n", "a b");
        assert out.contains("URI=\"/seg?u=k.bin&k=a%20b\"") : out;
        assert out.contains("#EXTINF:6.006,\n/seg?u=s.ts&k=a%20b&t=0\n") : out;
    }
}
