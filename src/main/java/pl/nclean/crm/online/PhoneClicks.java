package pl.nclean.crm.online;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import pl.nclean.crm.shared.BusinessDates;

/** Phone number clicks on the public site, kept only as daily sums. A click is not a conversation. */
@Service
public class PhoneClicks {
    // The address is public, so one day can never grow the table or a sum without limit.
    static final int PAGES_A_DAY = 200, CLICKS_A_DAY = 500;
    private final JdbcTemplate db;

    public PhoneClicks(JdbcTemplate db) {
        this.db = db;
    }

    public record Row(String kind, String label, long clicks) {}

    public record Report(long total, List<Row> channels, List<Row> landings) {}

    public void add(Origin origin) {
        var day = BusinessDates.today();
        db.update("""
            INSERT INTO phone_click AS p (day,channel,landing,clicks)
            SELECT ?,?,CASE WHEN count(*)<? THEN ? ELSE '' END,1 FROM phone_click WHERE day=?
            ON CONFLICT (day,channel,landing) DO UPDATE SET clicks=least(p.clicks+1,?)
            """, day, origin.channel(), PAGES_A_DAY, Objects.toString(origin.landing(), ""), day, CLICKS_A_DAY);
    }

    public Report report(LocalDate from, LocalDate to) {
        var rows = db.query(
                """
            SELECT k.kind,k.label,sum(p.clicks) FROM phone_click p
            CROSS JOIN LATERAL (VALUES ('channel',p.channel),('landing',nullif(p.landing,''))) k(kind,label)
            WHERE p.day BETWEEN ? AND ?
            GROUP BY k.kind,k.label ORDER BY sum(p.clicks) DESC,k.label NULLS LAST
            """,
                (r, i) -> new Row(
                        r.getString(1),
                        r.getString(1).equals("channel")
                                ? Origin.LABELS.get(r.getString(2))
                                : Origin.page(r.getString(2)),
                        r.getLong(3)),
                from,
                to);
        var channels = rows.stream().filter(r -> r.kind().equals("channel")).toList();
        return new Report(
                channels.stream().mapToLong(Row::clicks).sum(),
                channels,
                rows.stream().filter(r -> r.kind().equals("landing")).limit(20).toList());
    }
}
