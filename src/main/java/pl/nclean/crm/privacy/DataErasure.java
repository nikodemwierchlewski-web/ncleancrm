package pl.nclean.crm.privacy;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.nclean.crm.shared.BusinessDates;
import pl.nclean.crm.work.DayReviewService;

/** Permanent removal of personal data, always started by the owner. Nothing here runs on a schedule. */
@Service
public class DataErasure {
    public static final Set<Integer> MONTHS=Set.of(6,12,24,36);
    static final String NAME="Dane usunięte";
    static final String ADDRESS="Adres usunięty";
    // A closed inquiry is old only together with its request; accepted ones belong to the customer card.
    private static final String OLD_REQUEST="""
        q.state='DECLINED' AND q.erased_at IS NULL
        AND coalesce((SELECT c.submitted_at FROM contact_inquiry c WHERE c.id=q.contact_id),q.created_at)<?
        """;
    private static final String OLD_INQUIRY="""
        c.state='CLOSED' AND c.erased_at IS NULL AND c.submitted_at<?
        AND NOT EXISTS (SELECT 1 FROM online_request q WHERE q.contact_id=c.id)
        """;
    private static final String CLEAR_REQUEST="""
        UPDATE online_request q SET customer_name=?,phone='',address=CASE WHEN address IS NULL THEN NULL ELSE ? END,
            photo=NULL,erased_at=now()
        WHERE %s RETURNING contact_id
        """;
    private static final String CLEAR_INQUIRY="""
        UPDATE contact_inquiry c SET customer_name=?,phone='',email='',message='',erased_at=now() WHERE %s
        """;
    private static final String HISTORY="""
        ARRAY['customer_name','phone','address','work_note','completion_note','review_reason',
              'photo_before_exception','photo_after_exception']
        """;

    private final JdbcTemplate db;
    private final DayReviewService days;
    public DataErasure(JdbcTemplate db,DayReviewService days){this.db=db;this.days=days;}

    public record Old(int months,LocalDate before,int inquiries,int requests,int photos){
        public int total(){return inquiries+requests;}
    }
    public record Entry(String kind,Long customer,LocalDate before,int entries,LocalDate day){}

    public Old old(int months){
        if(!MONTHS.contains(months)) throw new IllegalArgumentException("Wybierz okres z listy.");
        return count(months,BusinessDates.today().minusMonths(months));
    }

    private Old count(int months,LocalDate before){
        var cutoff=cutoff(before);
        int inquiries=db.queryForObject("SELECT count(*) FROM contact_inquiry c WHERE "+OLD_INQUIRY,Integer.class,cutoff);
        return db.queryForObject("SELECT count(*),count(q.photo) FROM online_request q WHERE "+OLD_REQUEST,
            (r,i)->new Old(months,before,inquiries,r.getInt(1),r.getInt(2)),cutoff);
    }

    private static OffsetDateTime cutoff(LocalDate day){
        return day.atStartOfDay(BusinessDates.WARSAW).toOffsetDateTime();
    }

    @Transactional public int eraseOld(int months,int expected,String actor){
        lock();
        var old=old(months);
        if(old.total()!=expected) throw new IllegalArgumentException("Liczba zgłoszeń się zmieniła. Sprawdź ją i potwierdź ponownie.");
        if(expected==0) return 0;
        var cutoff=cutoff(old.before());
        var linked=db.queryForList(CLEAR_REQUEST.formatted(OLD_REQUEST),java.util.UUID.class,NAME,ADDRESS,cutoff);
        clearInquiries(linked);
        db.update(CLEAR_INQUIRY.formatted(OLD_INQUIRY),NAME,cutoff);
        db.update("INSERT INTO data_erasure(kind,received_before,entries,actor) VALUES('OLD',?,?,?)",old.before(),expected,actor);
        return expected;
    }

    private void clearInquiries(List<java.util.UUID> ids){
        db.update(CLEAR_INQUIRY.formatted("c.id=ANY(?::uuid[])"),NAME,
            ids.stream().filter(java.util.Objects::nonNull).toArray(java.util.UUID[]::new));
    }

    /** Empty when the customer can be erased now, otherwise what the owner has to finish first. */
    public String blocked(long customer){
        if(db.queryForObject("""
            SELECT EXISTS(SELECT 1 FROM booking WHERE customer_id=? AND removed_at IS NULL
                          AND (status='PLANNED' OR timer_started IS NOT NULL))
            """,Boolean.class,customer))
            return "Klient ma zaplanowaną wizytę. Najpierw zakończ ją lub anuluj.";
        String number=soleNumber(customer);
        if(!number.isEmpty()&&db.queryForObject("""
            SELECT EXISTS(SELECT 1 FROM online_request q WHERE state IN ('WAITING','AWAITING_REPLY') AND %1$s)
                OR EXISTS(SELECT 1 FROM contact_inquiry WHERE state<>'CLOSED' AND %1$s)
            """.formatted(SAME_NUMBER),Boolean.class,number,number))
            return "Klient ma otwarte zgłoszenie. Najpierw odpowiedz na nie lub je zamknij.";
        return "";
    }

    private static final String SAME_NUMBER="right(regexp_replace(phone,'[^0-9]','','g'),9)=?";

    /** Last nine digits, or empty when the number is missing or another card uses it too. */
    private String soleNumber(long customer){
        return db.queryForList("""
            SELECT n.number FROM crm_customer c
            CROSS JOIN LATERAL (SELECT right(regexp_replace(c.phone,'[^0-9]','','g'),9) AS number) n
            WHERE c.id=? AND length(n.number)=9 AND NOT EXISTS (
                SELECT 1 FROM crm_customer o WHERE o.id<>c.id AND right(regexp_replace(o.phone,'[^0-9]','','g'),9)=n.number)
            """,String.class,customer).stream().findFirst().orElse("");
    }

    @Transactional public void eraseCustomer(long id,long version,String actor){
        lock();
        var row=db.queryForList("SELECT version,erased_at FROM crm_customer WHERE id=? FOR UPDATE",id).stream().findFirst()
            .orElseThrow(()->new IllegalArgumentException("Nie znaleziono klienta."));
        if(row.get("erased_at")!=null) return;
        if(((Number)row.get("version")).longValue()!=version)
            throw new IllegalArgumentException("Kartoteka zmieniła się w innym oknie. Sprawdź ją i potwierdź ponownie.");
        String reason=blocked(id);
        if(!reason.isEmpty()) throw new IllegalArgumentException(reason);
        String number=soleNumber(id);
        // Imported visits may have no card; they are matched only by a number nobody else uses.
        Long[] visits=db.queryForList("SELECT id FROM booking WHERE customer_id=? OR (customer_id IS NULL AND ?<>'' AND "+SAME_NUMBER+")",
            Long.class,id,number,number).toArray(Long[]::new);
        var affected=new ArrayList<>(db.queryForList("""
            SELECT day FROM booking WHERE id=ANY(?) UNION SELECT from_day FROM booking_move WHERE booking_id=ANY(?)
            """,LocalDate.class,visits,visits));
        days.keepClosed(affected,()->clearVisits(visits));
        var linked=db.queryForList(CLEAR_REQUEST.formatted("""
            q.erased_at IS NULL AND (q.booking_id=ANY(?) OR (?<>'' AND %s))
            """.formatted(SAME_NUMBER)),java.util.UUID.class,NAME,ADDRESS,visits,number,number);
        clearInquiries(linked);
        db.update(CLEAR_INQUIRY.formatted("c.erased_at IS NULL AND ?<>'' AND "+SAME_NUMBER),NAME,number,number);
        db.update("UPDATE customer_contact SET note='' WHERE customer_id=?",id);
        db.update("""
            UPDATE crm_customer SET name=?,phone='',address='',notes='',referral_note='',active=false,
                callbacks_paused=true,contact_due=NULL,erased_at=now(),version=version+1 WHERE id=?
            """,NAME,id);
        db.update("INSERT INTO data_erasure(kind,customer_id,entries,actor) VALUES('CUSTOMER',?,?,?)",id,visits.length,actor);
    }

    private void clearVisits(Long[] visits){
        // The marker keeps a finished day complete after its photos are gone.
        db.update("""
            UPDATE booking b SET customer_name=?,phone='',address=?,work_note='',review_reason='',completion_note='',
                completion_no_notes=completion_no_notes OR completion_note<>'',
                photo_before_exception=CASE WHEN photo_before_exception<>'' OR EXISTS(SELECT 1 FROM booking_photo p
                    WHERE p.booking_id=b.id AND p.stage='BEFORE') THEN ? ELSE '' END,
                photo_after_exception=CASE WHEN photo_after_exception<>'' OR EXISTS(SELECT 1 FROM booking_photo p
                    WHERE p.booking_id=b.id AND p.stage='AFTER') THEN ? ELSE '' END,
                version=version+1
            WHERE id=ANY(?)
            """,NAME,ADDRESS,NAME,NAME,visits);
        db.update("DELETE FROM booking_photo WHERE booking_id=ANY(?)",(Object)visits);
        db.update("UPDATE booking_move SET reason='' WHERE booking_id=ANY(?)",(Object)visits);
        db.update("UPDATE booking_payment SET note='' WHERE booking_id=ANY(?)",(Object)visits);
        db.update("UPDATE booking_audit SET before_data=before_data-"+HISTORY+",after_data=after_data-"+HISTORY
            +" WHERE booking_id=ANY(?)",(Object)visits);
        db.update("UPDATE removal_audit SET before_data=before_data-"+HISTORY+",after_data=after_data-"+HISTORY
            +" WHERE kind='booking' AND entity_id=ANY(?)",(Object)visits);
        // The token stays, so an old browser tab still cannot book the same visit twice.
        db.update("UPDATE request_replay SET payload='{}' WHERE scope='BOOKING' AND entity_id=ANY(?)",(Object)visits);
    }

    public List<Entry> history(){
        return db.query("SELECT kind,customer_id,received_before,entries,created_at FROM data_erasure ORDER BY id DESC LIMIT 20",
            (r,i)->new Entry(r.getString(1),r.getObject(2,Long.class),r.getObject(3,LocalDate.class),r.getInt(4),
                r.getTimestamp(5).toInstant().atZone(BusinessDates.WARSAW).toLocalDate()));
    }


    private void lock(){ db.queryForObject("SELECT id FROM work_write_guard WHERE id=1 FOR UPDATE",Integer.class); }
}
