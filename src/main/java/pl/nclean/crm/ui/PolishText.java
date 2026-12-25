package pl.nclean.crm.ui;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;

import pl.nclean.crm.shared.BusinessDates;
import pl.nclean.crm.shared.DecimalInput;

/**
 * One spelling of amounts, quantities, dates and phone numbers for every screen; templates use it as #pl.
 * Text it cannot read, such as a rejected form value or a ready label, is shown unchanged instead of failing the page.
 */
public final class PolishText {
    private static final char HARD_SPACE='\u00a0';
    private static final DateTimeFormatter DAY=DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter STAMP=DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
    private static final Locale POLISH=Locale.forLanguageTag("pl");
    private static final DateTimeFormatter WEEKDAY=DateTimeFormatter.ofPattern("EEEE, d MMMM",POLISH);
    private static final DateTimeFormatter VISIT=DateTimeFormatter.ofPattern("EEEE, d MMMM, HH:mm",POLISH);

    /** "120 zł" when there are no grosze. For prices on the public pages; accounts use zl. */
    public String zlShort(BigDecimal value){
        return value.stripTrailingZeros().scale()<=0 ? number(value,0,0)+HARD_SPACE+"zł" : zl(value);
    }
    /** A place on the map, without directions. */
    public String map(String address){
        return "https://www.google.com/maps/search/?api=1&query="+URLEncoder.encode(address,StandardCharsets.UTF_8);
    }
    /** Link that opens a ready message on the owner's phone. "?&body=" is read by both Android and iOS. */
    public String sms(Object phone,String text){
        return "sms:"+phone+"?&body="+URLEncoder.encode(text,StandardCharsets.UTF_8).replace("+","%20");
    }

    /** Two decimals, or up to four when a unit price needs them. */
    public String zl(Object value){
        if(value==null)return "—";
        return number(value,2,4)+HARD_SPACE+"zł";
    }
    public String qty(Object value){
        return value==null ? "—" : number(value,0,4);
    }
    /** "1 zlecenie", "2 zlecenia", "5 zleceń". After "z" or "w" pass the forms that fit there. */
    public String count(Number value,String one,String few,String many){
        long n=value==null ? 0 : Math.abs(value.longValue());
        boolean teens=n%100>=12&&n%100<=14;
        return number(value==null ? 0 : value,0,0)+HARD_SPACE+(n==1 ? one : n%10>=2&&n%10<=4&&!teens ? few : many);
    }
    private static String number(Object value,int least,int most){
        BigDecimal read;
        try{read=value instanceof Number ? new BigDecimal(value.toString()) : DecimalInput.number(value.toString());}
        catch(NumberFormatException exception){return value.toString();}
        var exact=read.setScale(most,RoundingMode.HALF_UP).stripTrailingZeros();
        String text=exact.setScale(Math.max(least,exact.scale())).abs().toPlainString();
        int dot=text.indexOf('.');
        String whole=dot<0 ? text : text.substring(0,dot);
        return (exact.signum()<0 ? "−" : "")+whole.replaceAll("(?<=\\d)(?=(\\d{3})+$)",String.valueOf(HARD_SPACE))
            +(dot<0 ? "" : ","+text.substring(dot+1));
    }
    public String date(Object value){
        if(value==null)return "—";
        if(value instanceof java.sql.Date day)return DAY.format(day.toLocalDate());
        if(value instanceof LocalDate day)return DAY.format(day);
        var time=local(value);
        return time==null ? value.toString() : DAY.format(time);
    }
    public String stamp(Object value){
        if(value==null)return "—";
        var time=local(value);
        return time==null ? value.toString() : STAMP.format(time);
    }
    /** "poniedziałek, 28 grudnia": how people name a day when they talk about a visit in the coming weeks. */
    public String day(Object value){
        var time=value==null ? null : local(value);
        return time==null ? Objects.toString(value,"—") : WEEKDAY.format(time);
    }
    public String visit(Object value){
        var time=value==null ? null : local(value);
        return time==null ? Objects.toString(value,"—") : VISIT.format(time);
    }
    private static LocalDateTime local(Object value){
        if(value instanceof java.sql.Timestamp stamp)return stamp.toInstant().atZone(BusinessDates.WARSAW).toLocalDateTime();
        if(value instanceof OffsetDateTime stamp)return stamp.atZoneSameInstant(BusinessDates.WARSAW).toLocalDateTime();
        if(value instanceof java.time.Instant stamp)return stamp.atZone(BusinessDates.WARSAW).toLocalDateTime();
        if(value instanceof LocalDateTime stamp)return stamp;
        if(value instanceof LocalDate day)return day.atStartOfDay();
        return null;
    }
    /** Polish numbers in groups of three; other prefixes stay as saved. */
    public String phone(Object value){
        String text=value==null ? "" : value.toString().strip();
        String bare=text.replaceAll("[ ()-]","");
        String digits=bare.startsWith("+48") ? bare.substring(3) : bare;
        return digits.matches("\\d{9}")
            ? digits.substring(0,3)+HARD_SPACE+digits.substring(3,6)+HARD_SPACE+digits.substring(6) : text;
    }
}
