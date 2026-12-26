package pl.nclean.crm.online;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;

/** Quotes prepared for open requests. Every change is a new revision; only the latest one counts. */
final class SavedQuotes {
    private static final String LINES = """
        SELECT l.* FROM online_quote_line l JOIN online_request q ON q.id=l.request_id
        WHERE l.revision=q.revision AND q.state IN ('WAITING','AWAITING_REPLY')
        """;

    private final JdbcTemplate db;

    SavedQuotes(JdbcTemplate db) {
        this.db = db;
    }

    Map<Long, Offer> all() {
        return read("");
    }

    /** Null when the owner has not prepared a quote and the customer had no discount or additional services. */
    Offer of(long request) {
        return read(" AND q.id=?", request).get(request);
    }

    private Map<Long, Offer> read(String filter, Object... args) {
        var lines = new HashMap<Long, List<Offer.Line>>();
        db.query(
                LINES + filter + " ORDER BY l.request_id,l.service_id",
                rs -> {
                    lines.computeIfAbsent(rs.getLong("request_id"), id -> new ArrayList<>())
                            .add(new Offer.Line(
                                    rs.getLong("service_id"),
                                    rs.getString("name"),
                                    rs.getString("unit"),
                                    rs.getBigDecimal("quantity"),
                                    rs.getBigDecimal("base"),
                                    rs.getBigDecimal("price")));
                },
                args);
        var offers = new HashMap<Long, Offer>();
        lines.forEach((id, found) -> offers.put(id, new Offer(found)));
        return offers;
    }

    void store(long request, int revision, Offer offer) {
        for (var line : offer.lines())
            db.update(
                    """
                    INSERT INTO online_quote_line(request_id,revision,service_id,name,unit,quantity,base,price)
                    VALUES(?,?,?,?,?,?,?,?)
                    """,
                    request,
                    revision,
                    line.service(),
                    line.name(),
                    line.unit(),
                    line.quantity(),
                    line.base(),
                    line.price());
    }
}
