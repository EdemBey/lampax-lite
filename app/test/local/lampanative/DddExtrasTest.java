package local.lampanative;

import java.util.List;
import java.util.Map;

class DddExtrasTest {
    private static Online.Track t(String l, String u) {
        return new Online.Track(l, u);
    }

    void testPlayersDddFirstThenTheOthersOnce() {
        assert DddExtras.players(List.of("vimu", DddExtras.DDD, "vlc", "vimu", DddExtras.PLUS))
            .equals(List.of(DddExtras.PLUS, DddExtras.DDD, "vimu", "vlc"));
        assert DddExtras.players(List.of()).isEmpty();
        assert DddExtras.ddd(DddExtras.PLUS) && DddExtras.ddd(DddExtras.DDD) && !DddExtras.ddd("vimu");
    }

    void testOtherPlayersGetNoDddHeaders() {
        java.util.Map<String, String> h = java.util.Map.of("Referer", "r", "X-DDD-Quality", "q");
        assert DddExtras.headers(DddExtras.PLUS, h).size() == 2;
        assert DddExtras.headers("org.videolan.vlc", h).equals(java.util.Map.of("Referer", "r"));
    }

    void testTmdbIds() {
        java.util.Map<String, String> film = DddExtras.withIds(java.util.Map.of(), new Timeline.Playing("k", "movie_603", 0, 0, 0));
        assert film.get(DddExtras.IDS).contains("\"tmdb\":603") && !film.get(DddExtras.IDS).contains("season");
        java.util.Map<String, String> show = DddExtras.withIds(java.util.Map.of(), new Timeline.Playing("k", "tv_1396", 2, 3, 0,
            java.util.List.of(new Timeline.Episode(2, 3, "a", "", "u"), new Timeline.Episode(2, 4, "b", "", "v"))));
        assert show.get(DddExtras.IDS).contains("\"1\":{") && show.get(DddExtras.IDS).contains("\"episode\":4");
        assert DddExtras.withIds(java.util.Map.of(), new Timeline.Playing("k", "tv_1396", 1, 0, 0)).isEmpty();
        assert DddExtras.withIds(java.util.Map.of(), new Timeline.Playing("k", "", 0, 0, 0)).isEmpty();
        assert DddExtras.withIds(java.util.Map.of(), new Timeline.Playing("k", "tv_1396", 1, 1, 0,
            java.util.Collections.nCopies(100, new Timeline.Episode(1, 1, "a", "", "u")))).isEmpty(); // too long for a header
    }

    void testListOfTwoQualities() {
        String j = DddExtras.qualityJson(List.of(t("1080p", "https://a/1"), t("720p", "//a/2")), "https://a/1");
        assert Same.json(j, "[{\"name\":\"1080p\",\"url\":\"https://a/1\"},{\"name\":\"720p\",\"url\":\"https://a/2\"}]") : j;
    }

    void testAutoWhenThePlayedLinkIsNotListed() {
        String j = DddExtras.qualityJson(List.of(t("1080p", "https://a/1"), t("720p", "https://a/2")), "https://a/m");
        assert new org.json.JSONArray(j).getJSONObject(0).getString("name").equals("Auto") : j;
    }

    void testOneOrNoneIsNoMenu() {
        assert DddExtras.qualityJson(List.of(t("1080p", "https://a/1"), t("720p", "https://a/1")), "https://a/1") == null;
        assert DddExtras.qualityJson(List.of(t("x", "ftp://a")), "https://a/1") == null;
        assert DddExtras.withQuality(Map.of("A", "b"), null).equals(Map.of("A", "b"));
    }

    private static DddExtras.Item item(String url, long pos, String key, String seg, Online.Track... q) {
        return new DddExtras.Item(url, List.of(q), pos, key, seg, "");
    }

    void testHeadersOfAPlaylist() {
        List<DddExtras.Item> items = List.of(
            item("https://a/1", 0, "k0", "", t("1080p", "https://a/1"), t("720p", "https://a/1b")),
            item("https://a/2", 734000, "k1", "{\"url\":\"https://s\"}", t("1080p", "https://a/2"), t("720p", "https://a/2b")),
            item("https://a/3", 0, "", ""));
        Map<String, String> h = DddExtras.headers(Map.of("Referer", "r"), items, 1, "/voiceovers");
        assert h.get("Referer").equals("r") && h.get("X-DDD-Voiceover-Path").equals("/voiceovers");
        assert h.get("X-DDD-Quality").contains("https:") && h.get("X-DDD-Quality").contains("a\\/2") || h.get("X-DDD-Quality").contains("a/2") : h;
        assert Same.json(h.get("X-DDD-Item-Keys"), "{\"0\":\"k0\",\"1\":\"k1\"}") : h;
        assert h.get("X-DDD-Positions").equals("{\"1\":734000}") : h;
        assert Same.json(h.get("X-DDD-Segments"), "{\"1\":{\"url\":\"https://s\"}}") : h;
        assert h.get("X-DDD-Quality-Sources").contains("\"0\":[") && h.get("X-DDD-Quality-Sources").contains("\"1\":[")
            && !h.get("X-DDD-Quality-Sources").contains("\"2\"") : h;
    }

    void testOneItemSendsKeysAndPositionsNoSources() {
        Map<String, String> h = DddExtras.headers(Map.of(), List.of(item("https://a/1", 9000, "k", "", t("a", "https://a/1"), t("b", "https://a/2"))), 0, "");
        assert h.containsKey("X-DDD-Quality") && h.containsKey("X-DDD-Item-Keys") && h.containsKey("X-DDD-Positions");
        assert !h.containsKey("X-DDD-Quality-Sources") && !h.containsKey("X-DDD-Voiceover-Path") && !h.containsKey("X-DDD-Segments");
        assert DddExtras.headers(Map.of(), List.of(item("https://a/1", 0, "", "not json")), 0, null).isEmpty();
    }

    void testAudioByIndex() {
        List<DddExtras.Item> items = List.of(
            new DddExtras.Item("https://a/1", List.of(), 0, "", "", "{\"names\":[\"A\",\"B\"],\"pick\":1}"),
            new DddExtras.Item("https://a/2", List.of(), 0, "", "", ""),
            new DddExtras.Item("https://a/3", List.of(), 0, "", "", "not json"));
        Map<String, String> h = DddExtras.headers(Map.of(), items, 0, "");
        assert Same.json(h.get("X-DDD-Audio"), "{\"0\":{\"names\":[\"A\",\"B\"],\"pick\":1}}") : h;
        assert !DddExtras.headers(Map.of(), items.subList(1, 3), 0, "").containsKey("X-DDD-Audio");
        // Header values must be ASCII: DDD's okhttp refuses "Рус." and the stream fails to open.
        Map<String, String> ru = DddExtras.headers(Map.of(), List.of(
            new DddExtras.Item("https://a/1", List.of(), 0, "", "", "{\"names\":[\"Рус.\"],\"pick\":0}")), 0, "");
        assert Same.json(ru.get("X-DDD-Audio"), "{\"0\":{\"names\":[\"Рус.\"],\"pick\":0}}") && ru.get("X-DDD-Audio").contains("[\"\\u0420\\u0443\\u0441.\"]") : ru;
    }
}
