package pl.nclean.crm.online;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.nclean.crm.shared.BusinessDates;

@Service
@Transactional(readOnly = true)
public class SalesReport {
    private final JdbcTemplate db;

    public SalesReport(JdbcTemplate db) {
        this.db = db;
    }

    public record Row(
            String kind,
            String label,
            long requests,
            long waiting,
            long replies,
            long declined,
            long booked,
            long planned,
            long cancelled,
            long removed,
            long completed,
            long unconfirmed,
            BigDecimal revenue,
            long pendingQuotes,
            long phones) {
        public String conversion() {
            return percent(booked);
        }

        public String completion() {
            return percent(completed);
        }

        private String percent(long n) {
            if (requests == 0) return "—";
            return BigDecimal.valueOf(n)
                            .movePointRight(2)
                            .divide(BigDecimal.valueOf(requests), 1, RoundingMode.HALF_UP)
                            .toPlainString()
                            .replace('.', ',')
                    + "%";
        }
    }

    public record Report(Row total, List<Row> channels, List<Row> landings, List<Row> services, List<Row> forms) {}

    // Each inquiry is one row before grouping. A converted contact keeps its original date and appears only once,
    // and booking_id is unique, so a visit adds its price at most once in every grouping.
    public Report results(LocalDate from, LocalDate to) {
        if (from == null
                || to == null
                || from.isAfter(to)
                || from.getYear() < 2000
                || to.getYear() > 2100
                || to.isAfter(from.plusDays(365)))
            throw new IllegalArgumentException("Wybierz zakres od 1 do 366 dni.");
        var rows = db.query(
                """
            WITH leads AS (
                SELECT coalesce(c.submitted_at,q.created_at) AS received,q.state,q.booking_id,CASE WHEN q.erased_at IS NULL THEN right(regexp_replace(q.phone,'[^0-9]','','g'),9) ELSE q.token::text END AS person,q.channel,q.landing,
                       CASE WHEN c.id IS NULL THEN 'Kalendarz terminów' ELSE 'Formularz kontaktowy' END AS form,
                       CASE WHEN c.id IS NULL THEN s.name ELSE coalesce(nullif(c.offer,''),'Nie wybrano usługi') END AS service,
                       EXISTS (SELECT 1 FROM online_quote_line l
                               WHERE l.request_id=q.id AND l.revision=q.revision) AS quoted
                FROM online_request q JOIN service_definition s ON s.id=q.service_id
                LEFT JOIN contact_inquiry c ON c.id=q.contact_id
                UNION ALL
                SELECT c.submitted_at,c.state,NULL,CASE WHEN c.erased_at IS NULL THEN right(regexp_replace(c.phone,'[^0-9]','','g'),9) ELSE c.id::text END,c.channel,c.landing,'Formularz kontaktowy',
                       coalesce(nullif(c.offer,''),'Nie wybrano usługi'),false
                FROM contact_inquiry c WHERE NOT EXISTS (SELECT 1 FROM online_request q WHERE q.contact_id=c.id)
            )
            SELECT k.kind,k.label,count(q.state),
                count(*) FILTER(WHERE q.state='WAITING'),
                count(*) FILTER(WHERE q.state='AWAITING_REPLY'),
                count(*) FILTER(WHERE q.state IN ('DECLINED','CLOSED')),
                count(*) FILTER(WHERE q.state='ACCEPTED'),
                count(*) FILTER(WHERE b.status='PLANNED' AND b.removed_at IS NULL),
                count(*) FILTER(WHERE b.status='CANCELLED' AND b.removed_at IS NULL),
                count(*) FILTER(WHERE b.removed_at IS NOT NULL),
                count(*) FILTER(WHERE b.status='DONE' AND b.removed_at IS NULL),
                count(*) FILTER(WHERE b.status='DONE' AND b.removed_at IS NULL AND b.final_total IS NULL),
                coalesce(sum(b.final_total) FILTER(WHERE b.status='DONE' AND b.removed_at IS NULL),0),
                count(*) FILTER(WHERE q.state='AWAITING_REPLY' AND q.quoted),
                count(DISTINCT q.person)
            FROM leads q
            LEFT JOIN booking b ON b.id=q.booking_id
            CROSS JOIN LATERAL (VALUES ('all','Razem'),('channel',q.channel),('landing',q.landing),
                                       ('service',q.service),('form',q.form)) k(kind,label)
            WHERE q.received>=? AND q.received<?
            GROUP BY k.kind,k.label
            ORDER BY count(*) DESC,k.label NULLS LAST
            """,
                (r, i) -> new Row(
                        r.getString(1),
                        label(r.getString(1), r.getString(2)),
                        r.getLong(3),
                        r.getLong(4),
                        r.getLong(5),
                        r.getLong(6),
                        r.getLong(7),
                        r.getLong(8),
                        r.getLong(9),
                        r.getLong(10),
                        r.getLong(11),
                        r.getLong(12),
                        r.getBigDecimal(13),
                        r.getLong(14),
                        r.getLong(15)),
                from.atStartOfDay(BusinessDates.WARSAW).toOffsetDateTime(),
                to.plusDays(1).atStartOfDay(BusinessDates.WARSAW).toOffsetDateTime());
        var total = select(rows, "all").stream()
                .findFirst()
                .orElse(new Row("all", "Razem", 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, BigDecimal.ZERO, 0, 0));
        return new Report(
                total, select(rows, "channel"), select(rows, "landing"), select(rows, "service"), select(rows, "form"));
    }

    private static String label(String kind, String value) {
        return switch (kind) {
            case "channel" -> Origin.LABELS.get(value);
            case "landing" -> Origin.page(value);
            default -> value;
        };
    }

    private static List<Row> select(List<Row> rows, String kind) {
        return rows.stream().filter(r -> kind.equals(r.kind())).toList();
    }
}
