package pl.nclean.crm.online;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.nclean.crm.records.CustomerAcquisitionSource;

@Service
@Transactional(readOnly = true)
public class SalesBreakdown {
    private final JdbcTemplate db;

    public SalesBreakdown(JdbcTemplate db) {
        this.db = db;
    }

    public record Segment(
            String groupName,
            String label,
            long visits,
            BigDecimal revenue,
            BigDecimal remaining,
            long missing,
            long estimated,
            long unpriced,
            long clients,
            long returning,
            long unlinked) {}

    public record Report(
            Segment total,
            List<Segment> services,
            List<Segment> districts,
            List<Segment> sources,
            List<Segment> channels) {}

    // Group items before rolling up a visit. Never spread a mixed invoice by catalogue prices.
    public Report completed(LocalDate from, LocalDate to) {
        var rows = db.query(
                """
            WITH visits AS (
                SELECT b.id,b.customer_id,b.final_total,coalesce(c.source,'UNKNOWN') AS source,
                       coalesce(d.name,'Bez dzielnicy') AS district,q.channel,
                       EXISTS (SELECT 1 FROM booking old WHERE old.customer_id=b.customer_id
                           AND old.status='DONE' AND old.removed_at IS NULL AND old.day<?) AS returning_client
                FROM booking b LEFT JOIN crm_customer c ON c.id=b.customer_id
                LEFT JOIN district d ON d.id=b.route_district_id
                LEFT JOIN online_request q ON q.booking_id=b.id
                WHERE b.status='DONE' AND b.removed_at IS NULL AND b.day BETWEEN ? AND ?
            ), items AS (
                SELECT i.booking_id,i.service_id,s.name,i.final_amount,i.actual_source='STANDARD' AS estimated,
                       CASE WHEN i.actual_defined AND NOT usage.unknown AND NOT EXISTS (
                           SELECT 1 FROM booking_chemical f WHERE f.booking_id=i.booking_id
                             AND f.item_position=i.position AND f.quantity>0 AND NOT EXISTS (
                                 SELECT 1 FROM booking_actual_chemical a WHERE a.booking_id=i.booking_id
                                   AND a.item_position=i.position AND a.chemical_id=f.chemical_id AND a.unit=f.unit))
                         THEN usage.cost END AS cost
                FROM visits v JOIN booking_item i ON i.booking_id=v.id
                JOIN service_definition s ON s.id=i.service_id
                CROSS JOIN LATERAL (
                    SELECT coalesce(sum(a.amount),0) AS cost,count(*) FILTER(WHERE a.amount IS NULL)>0 AS unknown
                    FROM booking_actual_chemical a WHERE a.booking_id=i.booking_id AND a.item_position=i.position
                ) usage
            ), totals AS (
                SELECT v.id,count(DISTINCT i.service_id) AS services,
                       count(i.final_amount)=count(*) AND sum(i.final_amount)=v.final_total AS split,
                       CASE WHEN count(i.cost)=count(*) THEN sum(i.cost) END AS cost,
                       coalesce(bool_or(i.estimated),false) AS estimated
                FROM visits v LEFT JOIN items i ON i.booking_id=v.id GROUP BY v.id,v.final_total
            ), segments AS (
                SELECT v.id,k.kind,k.label,v.final_total AS money,t.cost,t.estimated
                FROM visits v JOIN totals t ON t.id=v.id
                CROSS JOIN LATERAL (VALUES ('all','Razem'),('district',v.district),('source',v.source),('channel',v.channel)) k(kind,label)
                UNION ALL
                SELECT v.id,'service',CASE WHEN t.services=1 OR t.split THEN i.name ELSE 'Bez podziału ceny' END,
                       CASE WHEN t.services>1 AND t.split THEN sum(i.final_amount) ELSE v.final_total END,
                       CASE WHEN count(i.cost)=count(*) THEN sum(i.cost) END,coalesce(bool_or(i.estimated),false)
                FROM visits v JOIN totals t ON t.id=v.id LEFT JOIN items i ON i.booking_id=v.id
                GROUP BY v.id,v.final_total,t.services,t.split,
                         CASE WHEN t.services=1 OR t.split THEN i.name ELSE 'Bez podziału ceny' END
            )
            SELECT k.kind,k.label,count(*) AS visits,sum(k.money) AS revenue,
                   CASE WHEN count(k.money)=count(*) AND count(k.cost)=count(*) THEN sum(k.money-k.cost) END AS remaining,
                   count(*) FILTER(WHERE k.cost IS NULL) AS missing,count(*) FILTER(WHERE k.estimated) AS estimated,
                   count(*) FILTER(WHERE k.money IS NULL) AS unpriced,count(DISTINCT v.customer_id) AS clients,
                   count(DISTINCT v.customer_id) FILTER(WHERE v.returning_client) AS returning_clients,
                   count(*) FILTER(WHERE v.customer_id IS NULL) AS unlinked
            FROM segments k JOIN visits v ON v.id=k.id GROUP BY k.kind,k.label
            ORDER BY k.kind,CASE WHEN k.kind IN ('source','channel') AND count(k.money)=count(*) AND count(k.cost)=count(*)
                THEN sum(k.money-k.cost) END DESC NULLS LAST,sum(k.money) DESC NULLS LAST,k.label
            """,
                (r, i) -> {
                    String kind = r.getString("kind"), label = r.getString("label");
                    if ("source".equals(kind))
                        label = CustomerAcquisitionSource.LABELS.getOrDefault(label, "Nieustalone");
                    if ("channel".equals(kind))
                        label = label == null ? "Bez zgłoszenia online" : Origin.LABELS.get(label);
                    return new Segment(
                            kind,
                            label,
                            r.getLong("visits"),
                            r.getBigDecimal("revenue"),
                            r.getBigDecimal("remaining"),
                            r.getLong("missing"),
                            r.getLong("estimated"),
                            r.getLong("unpriced"),
                            r.getLong("clients"),
                            r.getLong("returning_clients"),
                            r.getLong("unlinked"));
                },
                from,
                from,
                to);
        return new Report(
                rows.stream()
                        .filter(r -> r.groupName().equals("all"))
                        .findFirst()
                        .orElse(null),
                select(rows, "service"),
                select(rows, "district"),
                select(rows, "source"),
                select(rows, "channel"));
    }

    private static List<Segment> select(List<Segment> rows, String kind) {
        return rows.stream().filter(r -> kind.equals(r.groupName())).toList();
    }
}
