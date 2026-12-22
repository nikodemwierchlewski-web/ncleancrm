package pl.nclean.crm.work;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.nclean.crm.shared.BusinessDates;

@Service
@Transactional(readOnly=true)
public class AftercareService {
    private final JdbcTemplate db;
    public AftercareService(JdbcTemplate db){this.db=db;}

    static final String PROFILE="https://www.google.com/maps?cid=7440394264077176111";
    static final String REVIEW="Dziękujemy za skorzystanie z usług NClean! Czy zechcą Państwo podzielić się swoją opinią w Google? "
        +"Na naszym profilu proszę wybrać „Napisz opinię”. Każda uwaga jest dla nas cenna. "+PROFILE;
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd.MM.yyyy");

    public enum Kind { CARE, REVIEW }
    public record Entry(long booking,Kind kind,UUID confirmation,String recorded){}
    public record Draft(String kind,String label,String text,Entry sent){
        public UUID token(){return sent==null?UUID.randomUUID():sent.confirmation();}
    }
    public record Panel(List<Draft> drafts,String reminder,boolean paused,String previousReview){}

    static String message(Collection<String> categories){
        var tips=new ArrayList<String>();
        if(categories.contains("Tapicerka meblowa"))
            tips.add("Proszę wietrzyć pomieszczenie i poczekać z używaniem mebli lub materaca do pełnego wyschnięcia tapicerki.");
        if(categories.contains("Tapicerka samochodowa"))
            tips.add("Proszę przewietrzyć wnętrze auta i pozostawić wyprane elementy odkryte do całkowitego wyschnięcia.");
        if(categories.contains("Dywany i wykładziny"))
            tips.add("Proszę zapewnić przewiew i nie stawiać mebli na wilgotnym dywanie lub wykładzinie.");
        if(categories.contains("Polerowanie reflektorów"))
            tips.add("Przy myciu reflektorów proszę unikać ściernych preparatów i stosować się do zaleceń przekazanych przy odbiorze auta.");
        tips.add("W razie pytań po wizycie prosimy o kontakt. Pozdrawiamy, NClean");
        return "Dziękujemy za skorzystanie z usług NClean!\n"+String.join("\n",tips);
    }

    private Entry read(java.sql.ResultSet rs,int index) throws java.sql.SQLException{
        return new Entry(rs.getLong("booking_id"),Kind.valueOf(rs.getString("kind")),
            rs.getObject("confirmation",UUID.class),rs.getTimestamp("recorded_at").toInstant()
            .atZone(BusinessDates.WARSAW).format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")));
    }

    public List<Entry> history(long customer){
        return db.query("""
            SELECT f.* FROM visit_followup f JOIN booking b ON b.id=f.booking_id
            WHERE b.customer_id=? AND b.removed_at IS NULL ORDER BY f.recorded_at DESC,f.booking_id DESC,f.kind LIMIT 30
            """,this::read,customer);
    }

    public Panel panel(long id,Long customer){
        var categories=db.queryForList("""
            SELECT DISTINCT c.name FROM booking_item i JOIN service_definition s ON s.id=i.service_id
            JOIN service_category c ON c.id=s.category_id WHERE i.booking_id=?
            """,String.class,id);
        var sent=new EnumMap<Kind,Entry>(Kind.class);
        db.query("SELECT * FROM visit_followup WHERE booking_id=?",this::read,id).forEach(e->sent.put(e.kind(),e));
        var drafts=List.of(new Draft("CARE","Podziękowanie i zalecenia",message(categories),sent.get(Kind.CARE)),
            new Draft("REVIEW","Prośba o opinię Google",REVIEW,sent.get(Kind.REVIEW)));
        if(customer==null)return new Panel(drafts,"Brak powiązanej kartoteki klienta.",false,null);
        var info=db.queryForMap("""
            SELECT c.active,c.callbacks_paused,r.due,
                (SELECT max(f.recorded_at) FROM visit_followup f JOIN booking b ON b.id=f.booking_id
                 WHERE b.customer_id=c.id AND b.id<>? AND b.removed_at IS NULL AND f.kind='REVIEW') AS last_review,
                EXISTS(
                SELECT 1 FROM booking WHERE customer_id=c.id AND status='PLANNED' AND removed_at IS NULL AND day>=?
            ) AS planned FROM crm_customer c LEFT JOIN callback_schedule r ON r.id=c.id WHERE c.id=?
            """,id,BusinessDates.today(),customer);
        boolean paused=Boolean.TRUE.equals(info.get("callbacks_paused")) || !Boolean.TRUE.equals(info.get("active"));
        String reminder=paused?"Kontakt wstrzymany w kartotece klienta.":
            Boolean.TRUE.equals(info.get("planned"))?"Kolejna wizyta jest już zaplanowana.":
            info.get("due") instanceof java.sql.Date date?"Najbliższe przypomnienie o kontakcie · "+DATE.format(date.toLocalDate()):
            "Brak zaplanowanego przypomnienia.";
        var last=(java.sql.Timestamp)info.get("last_review");
        return new Panel(drafts,reminder,paused,last==null?null:DATE.format(last.toInstant().atZone(BusinessDates.WARSAW)));
    }

    @Transactional public boolean record(long id,long version,Kind kind,UUID confirmation,boolean undo){
        var allowed=db.queryForList("""
            SELECT b.id FROM booking b LEFT JOIN crm_customer c ON c.id=b.customer_id
            WHERE b.id=? AND b.version=? AND b.status='DONE' AND b.removed_at IS NULL AND NOT b.historical
              AND (? OR b.customer_id IS NULL OR (c.active AND NOT c.callbacks_paused)) FOR UPDATE OF b
            """,Long.class,id,version,undo);
        if(allowed.isEmpty())return false;
        if(undo)return db.update("DELETE FROM visit_followup WHERE booking_id=? AND kind=? AND confirmation=?",
            id,kind.name(),confirmation)==1;
        return db.update("""
            INSERT INTO visit_followup(booking_id,kind,confirmation) VALUES (?,?,?) ON CONFLICT DO NOTHING
            """,id,kind.name(),confirmation)==1;
    }
}
