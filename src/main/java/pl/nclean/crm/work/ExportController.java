package pl.nclean.crm.work;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import pl.nclean.crm.costs.CostService;
import pl.nclean.crm.records.CustomerAcquisitionSource;
import pl.nclean.crm.ui.PolishText;

/** Lists that Polish Excel opens in columns and can add up: semicolons, decimal commas, Polish headings. */
@Controller
public class ExportController {
    private record Column(String heading,Function<Map<String,Object>,Object> value){}

    private static final PolishText POLISH=new PolishText();
    private static final Map<String,String> STATUSES=Map.of("PLANNED","Zaplanowane","DONE","Wykonane","CANCELLED","Anulowane");

    private static final List<Column> CUSTOMERS=List.of(
        column("Nr","id"),column("Klient","name"),phone(),column("Adres","address"),column("Notatki","notes"),column("Aktywny","active"),
        new Column("Źródło",row->CustomerAcquisitionSource.LABELS.get(row.get("source"))),column("Kto polecił","referral_note"),
        column("Ostatni kontakt","last_contact"),column("Przypomnienie","contact_due"));

    private static final List<Column> ORDERS=List.of(
        column("Nr","id"),column("Dzień","day"),column("Godzina","starts"),column("Klient","customer_name"),phone(),column("Adres","address"),
        new Column("Stan",row->STATUSES.get(row.get("status"))),column("Usługi","service_label"),
        column("Wycena","quoted_total"),column("Kwota końcowa","final_total"),column("Zapłacono","paid"),column("Czas pracy (min)","work_minutes"),
        column("Ustalenia","work_note"),column("Notatka po wykonaniu","completion_note"),column("Bez uwag","completion_no_notes"),
        column("Powód braku zdjęcia przed","photo_before_exception"),column("Powód braku zdjęcia po","photo_after_exception"),
        column("Powód zmiany stanu","review_reason"));

    private static final List<Column> COSTS=List.of(
        column("Data","spent_on"),new Column("Rodzaj",row->CostService.CATEGORIES.getOrDefault(row.get("category"),"Paliwo")),
        column("Nazwa","title"),column("Sprzedawca","supplier"),column("Kwota","amount"),new Column("W wyniku firmy",ExportController::result),
        new Column("Rachunek w CRM",row->row.get("receipt_id")!=null),column("Notatka","note"));

    private final ExportQueries queries;
    private final CostService costs;

    public ExportController(ExportQueries queries,CostService costs){
        this.queries=queries;
        this.costs=costs;
    }

    @GetMapping("/export/customers.csv") ResponseEntity<byte[]> customers(){
        return csv("nclean-klienci.csv",CUSTOMERS,queries.customers());
    }

    @GetMapping("/export/orders.csv") ResponseEntity<byte[]> orders(){
        return csv("nclean-zlecenia.csv",ORDERS,queries.orders());
    }

    @GetMapping("/export/costs.csv") ResponseEntity<byte[]> costs(){
        return csv("nclean-wydatki.csv",COSTS,costs.ledger());
    }

    /** One rule per purchase, the same as on the "Wydatki" list, so nothing is counted twice. */
    private static String result(Map<String,Object> row){
        if("FUEL".equals(row.get("category")))return "przez zużycie paliwa";
        if("CHEMISTRY".equals(row.get("category")))return "przez zużycie na zleceniach";
        return switch((String)row.get("effect")){
            case "INVESTMENT"->"nie, inwestycja";
            case "COVERED"->"w koszcie stałym "+month(row.get("covered_month").toString());
            default->"tak";
        };
    }

    private static String month(String day){
        return day.substring(5,7)+"."+day.substring(0,4);
    }

    private static Column column(String heading,String field){
        return new Column(heading,row->row.get(field));
    }

    private static Column phone(){
        return new Column("Telefon",row->POLISH.phone(row.get("phone")).replace('\u00a0',' '));
    }

    private static ResponseEntity<byte[]> csv(String filename,List<Column> columns,List<Map<String,Object>> rows){
        var text=new StringBuilder("\ufeff");
        line(text,columns,Column::heading);
        for(var row:rows)line(text,columns,column->column.value().apply(row));
        return ResponseEntity.ok().contentType(new MediaType("text","csv",StandardCharsets.UTF_8)).cacheControl(CacheControl.noStore())
            .header("Content-Disposition","attachment; filename="+filename).body(text.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static void line(StringBuilder text,List<Column> columns,Function<Column,Object> value){
        text.append(columns.stream().map(column->cell(value.apply(column))).collect(Collectors.joining(";"))).append("\r\n");
    }

    /** Numbers stay numbers; typed text that a spreadsheet would run as a formula gets an apostrophe. */
    public static String cell(Object value){
        if(value instanceof BigDecimal number)return "\""+number.toPlainString().replace('.',',')+"\"";
        if(value instanceof Boolean yes)return yes ? "\"tak\"" : "\"nie\"";
        String s=value==null ? "" : value.toString();
        String trimmed=s.stripLeading();
        if(s.startsWith("\t")||s.startsWith("\r")||s.startsWith("\n")||!trimmed.isEmpty()&&"=+-@".indexOf(trimmed.charAt(0))>=0)s="'"+s;
        return "\""+s.replace("\"","\"\"")+"\"";
    }
}
