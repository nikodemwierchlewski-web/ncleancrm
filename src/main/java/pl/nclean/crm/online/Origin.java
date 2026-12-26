package pl.nclean.crm.online;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** Where one inquiry came from. The website sends "CHANNEL~/first-page"; a bad value never blocks the inquiry. */
public record Origin(String channel, String landing) {
    public static final Origin UNKNOWN = new Origin("UNKNOWN", null);
    public static final Map<String, String> LABELS;
    private static final Pattern FORMAT = Pattern.compile("([A-Z_]{1,12})~(/[A-Za-z0-9/._%-]{0,199})?");

    static {
        var labels = new LinkedHashMap<String, String>();
        labels.put("GOOGLE_SEO", "Google, wyszukiwarka");
        labels.put("GOOGLE_MAPS", "Mapy Google");
        labels.put("GOOGLE_ADS", "Reklama Google");
        labels.put("SEARCH", "Inna wyszukiwarka");
        labels.put("META", "Facebook / Instagram");
        labels.put("WEBSITE", "Inna strona lub link");
        labels.put("DIRECT", "Wejście bezpośrednie");
        labels.put("UNKNOWN", "Nieustalone");
        LABELS = Collections.unmodifiableMap(labels);
    }

    public static Origin parse(String value) {
        var match = FORMAT.matcher(value == null ? "" : value);
        if (!match.matches() || !LABELS.containsKey(match.group(1))) return UNKNOWN;
        return new Origin(match.group(1), match.group(2));
    }

    public String code() {
        return channel + "~" + (landing == null ? "" : landing);
    }

    public boolean known() {
        return !equals(UNKNOWN);
    }

    public String text() {
        return LABELS.get(channel) + (landing == null ? "" : " · wejście: " + page(landing));
    }

    static String page(String landing) {
        if (landing == null) return "Nieustalona";
        if (landing.equals("/")) return "Strona główna";
        try {
            return URLDecoder.decode(landing, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException malformed) {
            return landing;
        }
    }

    /** Suggested source of a new customer card. The owner can change it before saving. */
    public String customerSource() {
        return switch (channel) {
            case "GOOGLE_SEO", "GOOGLE_MAPS", "GOOGLE_ADS" -> channel;
            case "META" -> "FACEBOOK";
            default -> "UNKNOWN";
        };
    }
}
