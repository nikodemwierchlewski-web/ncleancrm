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
@Transactional(readOnly=true)
public class SalesReport {
    private final JdbcTemplate db;
    public SalesReport(JdbcTemplate db){this.db=db;}

    public record Row(String service,long requests,long waiting,long replies,long declined,long booked,
                      long planned,long cancelled,long removed,long completed,long unconfirmed,BigDecimal revenue,long pendingQuotes){
        public String conversion(){return percent(booked);}
        public String completion(){return percent(completed);}
        private String percent(long n){
            if(requests==0)return "—";
            return BigDecimal.valueOf(n).movePointRight(2).divide(BigDecimal.valueOf(requests),1,RoundingMode.HALF_UP)
                .toPlainString().replace('.',',')+"%";
        }
    }

    // Converted contacts keep their original submission date and appear only once.
    public List<Row> results(LocalDate from,LocalDate to){
        if(from==null||to==null||from.isAfter(to)||from.getYear()<2000||to.getYear()>2100||to.isAfter(from.plusDays(365)))
            throw new IllegalArgumentException("Wybierz zakres od 1 do 366 dni.");
        return db.query("""
            WITH leads AS (
                SELECT q.id,coalesce(c.submitted_at,q.created_at) AS received,q.state,q.booking_id,
                       CASE WHEN c.id IS NULL THEN s.name ELSE 'Formularz kontaktowy' END AS channel,
                       CASE WHEN c.id IS NULL THEN s.id END AS service_id,q.revision
                FROM online_request q JOIN service_definition s ON s.id=q.service_id
                LEFT JOIN contact_inquiry c ON c.id=q.contact_id
                UNION ALL
                SELECT NULL,c.submitted_at,c.state,NULL,'Formularz kontaktowy',NULL,NULL
                FROM contact_inquiry c WHERE NOT EXISTS (SELECT 1 FROM online_request q WHERE q.contact_id=c.id)
            )
            SELECT q.channel,count(*),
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
                count(*) FILTER(WHERE q.state='AWAITING_REPLY' AND EXISTS (
                    SELECT 1 FROM online_quote_line l WHERE l.request_id=q.id AND l.revision=q.revision))
            FROM leads q
            LEFT JOIN booking b ON b.id=q.booking_id
            WHERE q.received>=? AND q.received<?
            GROUP BY GROUPING SETS ((),(q.service_id,q.channel))
            ORDER BY grouping(q.channel) DESC,count(*) DESC,q.channel,q.service_id
            """,(r,i)->new Row(r.getString(1),r.getLong(2),r.getLong(3),r.getLong(4),r.getLong(5),
                r.getLong(6),r.getLong(7),r.getLong(8),r.getLong(9),r.getLong(10),r.getLong(11),r.getBigDecimal(12),r.getLong(13)),
                from.atStartOfDay(BusinessDates.WARSAW).toOffsetDateTime(),
                to.plusDays(1).atStartOfDay(BusinessDates.WARSAW).toOffsetDateTime());
    }
}
