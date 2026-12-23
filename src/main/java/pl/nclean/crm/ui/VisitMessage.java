package pl.nclean.crm.ui;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import pl.nclean.crm.shared.BusinessDates;

/** Ready text confirming a planned visit. The owner sends it from their own phone or messenger; the CRM sends nothing. */
public record VisitMessage(String text,String sms) {
    private static final PolishText PL=new PolishText();
    private static final DateTimeFormatter DAY=DateTimeFormatter.ofPattern("EEEE, d MMMM",Locale.forLanguageTag("pl"));

    /** Null for visits that are done, cancelled or already in the past. */
    public static VisitMessage of(Map<String,?> order,Collection<? extends Map<String,?>> items){
        return of(order,items,BusinessDates.today());
    }
    static VisitMessage of(Map<String,?> order,Collection<? extends Map<String,?>> items,LocalDate today){
        if(!"PLANNED".equals(order.get("status")) || order.get("day")==null) return null;
        var day=LocalDate.parse(order.get("day").toString());
        if(day.isBefore(today)) return null;
        String when=day.equals(today) ? "dzisiejszą " : day.equals(today.plusDays(1)) ? "jutrzejszą " : "";
        String starts=value(order,"starts"),address=value(order,"address"),phone=value(order,"phone");
        var text=new StringBuilder("Dzień dobry! Potwierdzam ").append(when).append("wizytę NClean.");
        text.append("\nTermin: ").append(DAY.format(day));
        if(starts.length()>=5) text.append(", godz. ").append(starts,0,5);
        if(!address.isEmpty()) text.append("\nAdres: ").append(address);
        // Lists of visits carry only the joined service names.
        String scope=items==null ? value(order,"service_label") : items.stream().map(VisitMessage::line).collect(Collectors.joining(", "));
        if(!scope.isEmpty()) text.append("\nZakres: ").append(scope);
        if(order.get("total") instanceof java.math.BigDecimal total && total.signum()>0) text.append("\nCena: ").append(PL.zl(total));
        text.append("\nGdyby coś się zmieniło, proszę o telefon lub wiadomość. Do zobaczenia!");
        String ready=text.toString().replace('\u00a0',' ');
        // "?&body=" is read by both Android and iOS.
        return new VisitMessage(ready,phone.isEmpty() ? null : "sms:"+phone+"?&body="+URLEncoder.encode(ready,StandardCharsets.UTF_8).replace("+","%20"));
    }
    private static String line(Map<String,?> item){
        String quantity=PL.qty(item.get("quantity"));
        return value(item,"name")+("1".equals(quantity) ? "" : " ("+quantity+" "+value(item,"unit")+")");
    }
    private static String value(Map<String,?> row,String key){
        return row.get(key)==null ? "" : row.get(key).toString().strip();
    }
}
