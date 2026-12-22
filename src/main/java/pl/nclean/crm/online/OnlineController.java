package pl.nclean.crm.online;

import java.util.*;
import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeParseException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.servlet.support.RequestContextUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pl.nclean.crm.calendar.CalendarService;
import pl.nclean.crm.fuel.ReceiptService;

@Controller
public class OnlineController {
    private final OnlineService online;
    private final CalendarService calendar;
    private final ReceiptService photos;
    public OnlineController(OnlineService online,CalendarService calendar,ReceiptService photos){
        this.online=online; this.calendar=calendar; this.photos=photos;
    }
    @org.springframework.beans.factory.annotation.Value("${crm.online.public:false}")
    private boolean publicForm;

    public record Option(long id,String label){}
    public record Window(String time,boolean free){}
    public record Availability(int minutes,List<Window> slots,String suggested){}

    // The CMS never needs customer records, pricing internals or the owner's calendar.
    @GetMapping("/rezerwacja/kalendarz") @ResponseBody
    ResponseEntity<?> calendar(@RequestParam(required=false) Long service,@RequestParam(required=false) Long area,
                               @RequestParam(defaultValue="1") BigDecimal qty,@RequestParam Map<String,String> params){
        var response=ResponseEntity.ok().cacheControl(CacheControl.noStore()).header("X-Robots-Tag","noindex, nofollow");
        if(service==null && area==null){
            var services=online.services().stream().map(s->new Option((Long)s.get("id"),s.get("name")+" · "+s.get("unit"))).toList();
            var areas=WroclawAreas.options(calendar.districts());
            return response.body(Map.of("services",services,"areas",areas,"demo",!publicForm));
        }
        try{
            if(service==null || area==null || qty.precision()>6 || qty.scale()<0)
                throw new IllegalArgumentException("Sprawdź usługę, ilość i dzielnicę.");
            var plan=online.plan(service,qty,area,values(params,"extra_"));
            return response.body(new Availability(plan.minutes(),plan.slots().stream()
                .map(s->new Window(s.time().toString(),s.free())).toList(),
                plan.free().stream().findFirst().map(LocalDateTime::toString).orElse(null)));
        }catch(IllegalArgumentException ex){
            return ResponseEntity.badRequest().cacheControl(CacheControl.noStore()).body(Map.of("message",ex.getMessage()));
        }
    }
    @GetMapping("/rezerwacja")
    String form(@RequestParam(required=false) Long service,@RequestParam(required=false) Long area,
                @RequestParam(defaultValue="1") BigDecimal qty,@RequestParam Map<String,String> params, Model m){
        m.addAttribute("demo",!publicForm);
        if(Boolean.TRUE.equals(m.getAttribute("submitted"))) return "online/form";
        m.addAttribute("services",online.services());
        m.addAttribute("areas",WroclawAreas.options(calendar.districts()));
        m.addAttribute("service",service);
        m.addAttribute("area",area);
        m.addAttribute("qty",qty);
        m.addAttribute("token",UUID.randomUUID());
        if(service!=null && area!=null) {
            try {
                var extras=values(params,"extra_");
                m.addAttribute("extras",extras);
                var plan=extras.isEmpty()?online.plan(service,qty,area):online.plan(service,qty,area,extras);
                m.addAttribute("plan",plan);
                var days=new LinkedHashMap<LocalDate,List<OnlineService.Slot>>();
                for(var slot:plan.slots()) days.computeIfAbsent(slot.time().toLocalDate(),k->new ArrayList<>()).add(slot);
                m.addAttribute("days",days);
                var free=plan.free();
                Object retry=m.getAttribute("retrySlot");
                String requested=retry==null?params.get("preferred"):retry.toString();
                var choice=requested==null?free.stream().findFirst():free.stream().filter(t->t.toString().equals(requested)).findFirst();
                if(requested!=null && !requested.equals("ask") && choice.isEmpty() && retry==null)
                    m.addAttribute("slotExpired",true);
                m.addAttribute("suggestion",choice.orElse(null));
                m.addAttribute("noSlots",free.isEmpty());
            }catch(IllegalArgumentException ex){m.addAttribute("error",ex.getMessage());}
        }
        return "online/form";
    }
    @PostMapping("/rezerwacja")
    String send(@RequestParam UUID token,@RequestParam String name,@RequestParam String phone,@RequestParam String address,
                @RequestParam long area,@RequestParam long service,@RequestParam BigDecimal qty,
                @RequestParam String slot,@RequestParam(required=false) MultipartFile photo,@RequestParam Map<String,String> params,Model m,RedirectAttributes flash){
        try {
            var time=slot.equals("ask")?null:LocalDateTime.parse(slot);
            var extras=values(params,"extra_");
            byte[] image=photo==null||photo.isEmpty()?null:photos.normalize(photo);
            if(extras.isEmpty()) online.submit(token,name,phone,address,area,service,qty,time,image);
            else online.submit(token,name,phone,address,area,service,qty,time,image,extras);
            flash.addFlashAttribute("submitted",true);
            flash.addFlashAttribute("requestedTime",time);
            return "redirect:/rezerwacja?sent=1";
        }catch(IllegalArgumentException|DateTimeParseException ex){
            m.addAttribute("error",ex instanceof DateTimeParseException?"Wybierz termin.":ex.getMessage());
            m.addAttribute("retrySlot",slot);
            m.addAttribute("draft",Map.of("name",name,"phone",phone,"address",address));
            return form(service,area,qty,params,m);
        }
    }
    private Map<Long,BigDecimal> values(Map<String,String> params,String prefix){
        var result=new LinkedHashMap<Long,BigDecimal>();
        params.forEach((key,value)->{
            if(!key.startsWith(prefix)||value.isBlank()) return;
            if(!value.matches("-?[0-9]{1,10}([.,][0-9]{1,2})?") || !key.substring(prefix.length()).matches("[0-9]{1,18}"))
                throw new IllegalArgumentException("Sprawdź ilości i kwoty. Użyj najwyżej dwóch miejsc po przecinku.");
            result.put(Long.parseLong(key.substring(prefix.length())),new BigDecimal(value.replace(',','.')));
        });
        return result;
    }
    @GetMapping("/online/contact/{id}/quote")
    String contactQuote(@PathVariable UUID id,Model model,RedirectAttributes flash){
        try{
            var draft=online.contactDraft(id);
            var lead=draft.lead();
            model.addAttribute("draft",draft);
            model.addAttribute("areas",calendar.districts());
            model.addAttribute("editor",new OnlineService.Editor(lead.name(),lead.revision(),online.services()));
            model.addAttribute("id",id);
            return "online/quote";
        }catch(IllegalArgumentException ex){
            flash.addFlashAttribute("error",ex.getMessage());
            return "redirect:/online#contacts";
        }
    }

    private String quoteSaved(HttpServletRequest http,HttpServletResponse response,
                              RedirectAttributes flash,long id,String message) {
        String target="/online#request-"+id;
        if(!"1".equals(http.getHeader("X-Nclean-Quote"))){
            flash.addFlashAttribute("message",message);
            return "redirect:"+target;
        }
        // Let the browser perform the only GET, so it receives the flash message.
        String location=http.getContextPath()+target;
        RequestContextUtils.getOutputFlashMap(http).put("message",message);
        RequestContextUtils.saveOutputFlashMap(location,http,response);
        response.setHeader("Location",location);
        response.setStatus(HttpServletResponse.SC_NO_CONTENT);
        return null;
    }

    @PostMapping("/online/contact/{id}/quote")
    String convert(HttpServletRequest http,@PathVariable UUID id,@RequestParam int revision,@RequestParam String phone,
            @RequestParam String address,@RequestParam long area,@RequestParam Map<String,String> params,
            Model model,HttpServletResponse response,RedirectAttributes flash){
        try{
            long request=online.convert(id,revision,phone,address,area,
                values(params,"amount_"),values(params,"change_"),values(params,"base_"));
            return quoteSaved(http,response,flash,request,"Zapisano wycenę. Wybierz godzinę do zaproponowania klientowi.");
        }catch(IllegalArgumentException ex){
            response.setStatus(422);
            model.addAttribute("message",ex.getMessage());
            return "records/error";
        }
    }

    @GetMapping("/online/{id}/quote")
    String editor(@PathVariable long id,Model model,RedirectAttributes flash){
        try{
            model.addAttribute("editor",online.editor(id));
            model.addAttribute("id",id);
            return "online/quote";
        }catch(IllegalArgumentException ex){
            flash.addFlashAttribute("error",ex.getMessage());
            return "redirect:/online";
        }
    }
    @PostMapping("/online/{id}/quote")
    String saveQuote(HttpServletRequest http,@PathVariable long id,@RequestParam int revision,@RequestParam Map<String,String> params,RedirectAttributes flash,Model model,HttpServletResponse response){
        try{
            online.saveOffer(id,revision,values(params,"amount_"),values(params,"change_"),values(params,"base_"));
            return quoteSaved(http,response,flash,id,"Zapisano wycenę. Sprawdź termin i skopiuj wiadomość.");
        }catch(IllegalArgumentException ex){
            response.setStatus(422);
            model.addAttribute("message",ex.getMessage());
            return "records/error";
        }
    }
    @org.springframework.beans.factory.annotation.Autowired(required=false)
    private ContactImport contactImport;

    @GetMapping("/online")
    String inbox(@RequestParam(defaultValue="false") boolean archive,
                 @RequestParam(defaultValue="0") int page, Model m){
        page=Math.max(0,page);
        var contacts=online.contacts(archive,page);
        m.addAttribute("contacts",contacts.stream().limit(10).toList());
        m.addAttribute("page",page);
        m.addAttribute("hasNext",contacts.size()>10);
        m.addAttribute("archive",archive);
        m.addAttribute("syncEnabled",contactImport!=null);
        m.addAttribute("syncError",contactImport!=null && contactImport.unavailable());
        m.addAttribute("converted",archive ? online.converted(contacts) : Map.of());
        if (archive) return "online/inbox";
        m.addAttribute("acquisitionSources",pl.nclean.crm.records.CustomerAcquisitionSource.LABELS);
        var inbox=online.inbox();
        var routing=online.routing();
        m.addAttribute("routing",routing);
        m.addAttribute("pairs",online.pairs(routing));
        m.addAttribute("requests",inbox.requests());
        m.addAttribute("hours",inbox.hours());
        return "online/inbox";
    }

    @PostMapping("/online/contact/{id}")
    String updateContact(@PathVariable UUID id,@RequestParam int revision,@RequestParam String state,
                         RedirectAttributes flash){
        if(!online.contactState(id,revision,state))
            flash.addFlashAttribute("error","Status zmienił się lub zgłoszenie nie istnieje. Sprawdź listę.");
        else flash.addFlashAttribute("message",switch(state) {
            case "CLOSED" -> "Zapytanie przeniesiono do archiwum.";
            case "AWAITING_REPLY" -> "Oznaczono jako oczekujące na odpowiedź.";
            default -> "Przywrócono do nowych zapytań.";
        });
        return "redirect:/online#contacts";
    }
    @GetMapping("/online/{id}/photo") @ResponseBody
    ResponseEntity<byte[]> image(@PathVariable long id){
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.IMAGE_JPEG).body(online.photo(id));
    }
    @PostMapping("/online/routing")
    String routing(@RequestParam int travel,@RequestParam int setup,@RequestParam int pack,
                   @RequestParam long version,@RequestParam(required=false) List<String> links,
                   RedirectAttributes flash,Model model,HttpServletResponse response){
        try{
            online.configure(travel,setup,pack,version,links==null?List.of():links);
            flash.addFlashAttribute("message","Zapisano ustawienia dojazdów. Umówione wizyty pozostały bez zmian.");
            return "redirect:/online";
        }catch(IllegalArgumentException ex){
            response.setStatus(422);
            model.addAttribute("message",ex.getMessage());
            return "records/error";
        }
    }
    @PostMapping("/online/hours")
    String save(@RequestParam Map<String,String> p,RedirectAttributes flash){
        try{online.hours(p); flash.addFlashAttribute("message","Zapisano godziny dostępności.");}
        catch(IllegalArgumentException|DateTimeParseException ex){flash.addFlashAttribute("error","Sprawdź godziny rozpoczęcia i zakończenia.");}
        return "redirect:/online";
    }
    @PostMapping("/online/{id}/reply")
    String reply(@PathVariable long id,@RequestParam boolean awaiting,RedirectAttributes flash){
        try{
            online.awaiting(id,awaiting);
            flash.addFlashAttribute("message",awaiting?"Czekasz na odpowiedź klienta. Termin pozostaje wolny.":"Przywrócono do nowych zgłoszeń.");
        }catch(IllegalArgumentException ex){flash.addFlashAttribute("error",ex.getMessage());}
        return "redirect:/online";
    }
    @PostMapping("/online/{id}")
    String decide(@PathVariable long id,@RequestParam String action,@RequestParam(required=false) LocalDateTime time,
                  @RequestParam(required=false) BigDecimal price,@RequestParam(required=false) Long customerChoice,@RequestParam(defaultValue="UNKNOWN") String source,
                  @RequestParam(defaultValue="0") int revision,RedirectAttributes flash,Model model,HttpServletResponse response){
        try{
            if(!Set.of("accept","decline").contains(action)) throw new IllegalArgumentException("Wybierz działanie.");
            var booking=online.decide(id,action.equals("decline"),time,price,customerChoice,revision,source);
            if(booking!=null)return "redirect:/work/"+booking;
            flash.addFlashAttribute("message","Odrzucono zgłoszenie.");
        }catch(IllegalArgumentException ex){
            response.setStatus(422);
            model.addAttribute("message",ex.getMessage());
            return "records/error";
        }
        return "redirect:/online";
    }
}
