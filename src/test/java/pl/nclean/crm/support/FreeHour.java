package pl.nclean.crm.support;

import java.time.LocalDate;
import java.time.LocalTime;
import org.springframework.jdbc.core.JdbcTemplate;

/** First full hour with three free hours, because CRM rejects overlapping planned visits. */
public final class FreeHour {
    private FreeHour() {}
    public static LocalTime on(JdbcTemplate db, LocalDate day, int from) {
        return LocalTime.of(db.queryForObject("""
            SELECT min(h) FROM generate_series(?,20) h WHERE NOT EXISTS (
              SELECT 1 FROM visit_window w WHERE w.planned
               AND w.begins < ?::date + make_interval(hours => h + 3)
               AND w.ends > ?::date + make_interval(hours => h))
            """, Integer.class, from, day, day), 0);
    }
}
