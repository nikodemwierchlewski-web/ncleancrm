package pl.nclean.crm.online;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeParseException;
import java.util.*;
import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.support.RequestContextUtils;
import pl.nclean.crm.calendar.CalendarService;
import pl.nclean.crm.fuel.ReceiptService;
import pl.nclean.crm.shared.BusinessDates;
import pl.nclean.crm.shared.WroclawAreas;

@Controller
public class OnlineController {
    private final OnlineService online;
    private final CalendarService calendar;
    private final ReceiptService photos;
    private final PhoneClicks phones;

    public OnlineController(OnlineService online, CalendarService calendar, ReceiptService photos, PhoneClicks phones) {
        this.online = online;
        this.calendar = calendar;
        this.photos = photos;
        this.phones = phones;
    }

    @org.springframework.beans.factory.annotation.Value("${crm.online.public:false}")
    private boolean publicForm;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private BookingNotice bookingNotice;

    /**
     * @param site nazwy z cennika na nclean.pl i ile sztuk tej usługi znaczy jedna pozycja
     * @param price cena „od” za jednostkę, taka jak w cenniku na stronie
     * @param note warunek usługi, o którym klient ma wiedzieć przed wyborem godziny, albo null
     */
    public record Option(
            long id,
            String label,
            String unit,
            String group,
            BigDecimal price,
            Map<String, Integer> site,
            String note) {}

    public record Window(String time, boolean free, boolean near) {}

    public record Availability(int minutes, List<Window> slots, String suggested) {}

    // The CMS never needs customer records or the owner's calendar. Prices are the published "from" ones.
    @GetMapping("/rezerwacja/kalendarz")
    @ResponseBody
    ResponseEntity<?> calendar(
            @RequestParam(required = false) Long service,
            @RequestParam(required = false) Long area,
            @RequestParam(defaultValue = "1") BigDecimal qty,
            @RequestParam Map<String, String> params) {
        var response =
                ResponseEntity.ok().cacheControl(CacheControl.noStore()).header("X-Robots-Tag", "noindex, nofollow");
        if (service == null && area == null) {
            var offered = bookable();
            var names = offered.stream().map(s -> (String) s.get("name")).collect(java.util.stream.Collectors.toSet());
            var services = offered.stream()
                    .map(s -> new Option(
                            (Long) s.get("id"),
                            (String) s.get("name"),
                            (String) s.get("unit"),
                            (String) s.get("category"),
                            (BigDecimal) s.get("price"),
                            PickedServices.siteNames((String) s.get("name"), names),
                            PickedServices.condition((String) s.get("name"))))
                    .toList();
            var areas = WroclawAreas.options(calendar.districts());
            return response.body(Map.of(
                    "services",
                    services,
                    "quoted",
                    PickedServices.quotedNames(),
                    "areas",
                    areas,
                    "days",
                    online.overview(),
                    "discount",
                    Offer.NEAR_DISCOUNT,
                    "minimum",
                    Offer.MINIMUM,
                    "demo",
                    !publicForm));
        }
        try {
            if (service == null || area == null || qty.precision() > 6 || qty.scale() < 0)
                throw new IllegalArgumentException("Sprawdź usługę, ilość i dzielnicę.");
            var plan = online.plan(service, qty, area, values(params, "extra_"))
                    .forClient(LocalDateTime.now(BusinessDates.WARSAW), null);
            return response.body(new Availability(
                    plan.minutes(),
                    plan.slots().stream()
                            .map(s -> new Window(s.time().toString(), s.free(), s.near()))
                            .toList(),
                    plan.free().stream()
                            .findFirst()
                            .map(LocalDateTime::toString)
                            .orElse(null)));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest()
                    .cacheControl(CacheControl.noStore())
                    .body(Map.of("message", ex.getMessage()));
        }
    }

    @GetMapping("/rezerwacja")
    String form(
            @RequestParam(required = false) Long service,
            @RequestParam(required = false) Long area,
            @RequestParam(defaultValue = "1") BigDecimal qty,
            @RequestParam Map<String, String> params,
            Model m) {
        m.addAttribute("demo", !publicForm);
        if (Boolean.TRUE.equals(m.getAttribute("submitted"))) return "online/form";
        var services = bookable();
        m.addAttribute("services", services);
        m.addAttribute(
                "serviceGroups",
                services.stream()
                        .collect(java.util.stream.Collectors.groupingBy(
                                s -> (String) s.get("category"),
                                LinkedHashMap::new,
                                java.util.stream.Collectors.toList())));
        m.addAttribute("discount", Offer.NEAR_DISCOUNT);
        m.addAttribute("areas", WroclawAreas.options(calendar.districts()));
        m.addAttribute("service", service);
        m.addAttribute("area", area);
        m.addAttribute("qty", qty);
        m.addAttribute("token", UUID.randomUUID());
        m.addAttribute("origin", Origin.parse(params.get("_z")));
        if (service == null || area == null) return "online/form";
        try {
            var extras = values(params, "extra_");
            m.addAttribute("extras", extras);
            var retry = (String) m.getAttribute("retrySlot");
            var plan = (extras.isEmpty() ? online.plan(service, qty, area) : online.plan(service, qty, area, extras))
                    .forClient(LocalDateTime.now(BusinessDates.WARSAW), retry);
            m.addAttribute("plan", plan);
            m.addAttribute("chosen", chosen(service, qty, extras));
            m.addAttribute(
                    "conditions",
                    services.stream()
                            .filter(s -> s.get("id").equals(service) || extras.containsKey(s.get("id")))
                            .map(s -> PickedServices.condition((String) s.get("name")))
                            .filter(Objects::nonNull)
                            .toList());
            showPrice(m, online.price(service, qty, extras));
            showHours(m, plan, params.get("preferred"), retry);
        } catch (IllegalArgumentException ex) {
            m.addAttribute("error", ex.getMessage());
        }
        return "online/form";
    }

    /** Without a price in the catalogue the service is quoted individually. */
    private static void showPrice(Model m, Offer offer) {
        if (offer.lines().stream().anyMatch(line -> line.base().signum() <= 0)) return;
        m.addAttribute("price", Offer.atLeast(offer.total()));
        m.addAttribute("nearPrice", Offer.atLeast(offer.nearby().total()));
        if (offer.belowMinimum()) m.addAttribute("minimum", Offer.MINIMUM);
    }

    /** preferred: the hour picked in the calendar. retry: the hour from a form that came back with an error. */
    private static void showHours(Model m, OnlineService.Plan plan, String preferred, String retry) {
        m.addAttribute(
                "days",
                plan.slots().stream()
                        .collect(java.util.stream.Collectors.groupingBy(
                                slot -> slot.time().toLocalDate(),
                                LinkedHashMap::new,
                                java.util.stream.Collectors.toList())));
        var free = plan.free();
        String requested = retry == null ? preferred : retry;
        boolean ask = "ask".equals(requested);
        var choice = free.stream()
                .filter(time -> requested == null || time.toString().equals(requested))
                .findFirst();
        if (preferred != null && retry == null && !ask && choice.isEmpty()) m.addAttribute("slotExpired", true);
        m.addAttribute("suggestion", choice.orElse(null));
        m.addAttribute("near", choice.isPresent() && plan.near(choice.get()));
        // The hour was picked in the calendar a moment ago, so the form starts from the client's details.
        m.addAttribute("picked", choice.isPresent() && requested != null || ask);
        m.addAttribute("noSlots", free.isEmpty());
    }

    @PostMapping("/rezerwacja")
    String send(
            @RequestParam UUID token,
            @RequestParam String name,
            @RequestParam String phone,
            @RequestParam(required = false) String address,
            @RequestParam long area,
            @RequestParam long service,
            @RequestParam BigDecimal qty,
            @RequestParam String slot,
            @RequestParam(required = false) MultipartFile photo,
            @RequestParam Map<String, String> params,
            Model m,
            RedirectAttributes flash) {
        try {
            var time = slot.equals("ask") ? null : LocalDateTime.parse(slot);
            var extras = values(params, "extra_");
            byte[] image = photo == null || photo.isEmpty() ? null : photos.normalize(photo);
            boolean added = online.submit(new OnlineService.BookingForm(
                    token,
                    name,
                    phone,
                    address,
                    area,
                    service,
                    qty,
                    time,
                    image,
                    extras,
                    Origin.parse(params.get("_z"))));
            if (added && bookingNotice != null) bookingNotice.received(token);
            flash.addFlashAttribute("submitted", true);
            flash.addFlashAttribute("requestedTime", time);
            if (online.discounted(token)) flash.addFlashAttribute("discount", Offer.NEAR_DISCOUNT);
            return "redirect:/rezerwacja?sent=1";
        } catch (IllegalArgumentException | DateTimeParseException ex) {
            m.addAttribute("error", ex instanceof DateTimeParseException ? "Wybierz termin." : ex.getMessage());
            m.addAttribute("retrySlot", slot);
            m.addAttribute("draft", Map.of("name", name, "phone", phone, "address", Objects.toString(address, "")));
            return form(service, area, qty, params, m);
        }
    }

    @PostMapping("/rezerwacja/telefon")
    ResponseEntity<Void> phoneClick(
            @RequestParam(name = "_z", required = false) String origin,
            @RequestHeader(name = "Sec-Fetch-Site", required = false) String site,
            HttpServletRequest request) {
        // Other websites and the owner checking their own page do not count.
        if ((site == null || site.equals("same-origin")) && !request.isUserInRole("OWNER"))
            phones.add(Origin.parse(origin));
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
    /** Services whose hour the client can pick without asking for a price first. */
    private List<Map<String, Object>> bookable() {
        return online.services().stream()
                .filter(s -> !PickedServices.quotedFirst((String) s.get("name")))
                .toList();
    }
    /** "Narożnik × 2, Pranie wykładziny × 12 m²": the client sees in one line what the hours are for. */
    private String chosen(long service, BigDecimal qty, Map<Long, BigDecimal> extras) {
        var amounts = new LinkedHashMap<Long, BigDecimal>(Map.of(service, qty));
        extras.forEach(amounts::putIfAbsent);
        var text = new pl.nclean.crm.ui.PolishText();
        return online.services().stream()
                .filter(s -> amounts.containsKey(s.get("id")))
                .sorted(Comparator.comparing(s -> !s.get("id").equals(service)))
                .map(s -> s.get("name") + " × " + text.qty(amounts.get(s.get("id")))
                        + ("m²".equals(s.get("unit")) ? " m²" : ""))
                .collect(java.util.stream.Collectors.joining(", "));
    }

    private Map<Long, BigDecimal> values(Map<String, String> params, String prefix) {
        var result = new LinkedHashMap<Long, BigDecimal>();
        params.forEach((key, value) -> {
            if (!key.startsWith(prefix) || value.isBlank()) return;
            if (!value.matches("-?[0-9]{1,10}([.,][0-9]{1,2})?")
                    || !key.substring(prefix.length()).matches("[0-9]{1,18}"))
                throw new IllegalArgumentException("Sprawdź ilości i kwoty. Użyj najwyżej dwóch miejsc po przecinku.");
            result.put(Long.parseLong(key.substring(prefix.length())), new BigDecimal(value.replace(',', '.')));
        });
        return result;
    }

    @GetMapping("/online/contact/{id}/quote")
    String contactQuote(@PathVariable UUID id, Model model, RedirectAttributes flash) {
        try {
            var draft = online.contactDraft(id);
            var lead = draft.lead();
            model.addAttribute("draft", draft);
            model.addAttribute("areas", calendar.districts());
            // The ticked services go first with their quantities, then the asked one. The rest of the price list stays
            // below.
            var services = new ArrayList<Map<String, Object>>();
            for (var item : online.services()) {
                var service = new LinkedHashMap<>(item);
                if (draft.amounts().containsKey(item.get("id")))
                    service.put("qty", draft.amounts().get(item.get("id")));
                services.add(service);
            }
            java.util.function.Predicate<Map<String, Object>> asked =
                    s -> s.containsKey("qty") || draft.suited().contains(s.get("id"));
            services.sort(Comparator.comparing((Map<String, Object> s) -> !s.containsKey("qty"))
                    .thenComparing(s -> !asked.test(s)));
            long suited = services.stream().filter(asked).count();
            model.addAttribute("suited", suited);
            model.addAttribute("editor", new OnlineService.Editor(lead.name(), lead.revision(), services));
            model.addAttribute("id", id);
            return "online/quote";
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
            return "redirect:/online#contacts";
        }
    }

    private static String card(long id) {
        return "/online?open=" + id + "#request-" + id;
    }

    private String quoteSaved(
            HttpServletRequest http, HttpServletResponse response, RedirectAttributes flash, long id, String message) {
        String target = card(id);
        String at = "request-" + id;
        if (!"1".equals(http.getHeader("X-Nclean-Quote"))) {
            flash.addFlashAttribute("message", message);
            flash.addFlashAttribute("noticeAt", at);
            return "redirect:" + target;
        }
        // Let the browser perform the only GET, so it receives the flash message.
        String location = http.getContextPath() + target;
        RequestContextUtils.getOutputFlashMap(http).putAll(Map.of("message", message, "noticeAt", at));
        RequestContextUtils.saveOutputFlashMap(location, http, response);
        response.setHeader("Location", location);
        response.setStatus(HttpServletResponse.SC_NO_CONTENT);
        return null;
    }

    @PostMapping("/online/contact/{id}/quote")
    String convert(
            HttpServletRequest http,
            @PathVariable UUID id,
            @RequestParam int revision,
            @RequestParam String phone,
            @RequestParam(required = false) String address,
            @RequestParam long area,
            @RequestParam Map<String, String> params,
            Model model,
            HttpServletResponse response,
            RedirectAttributes flash) {
        try {
            long request = online.convert(
                    id,
                    revision,
                    phone,
                    address,
                    area,
                    values(params, "amount_"),
                    values(params, "change_"),
                    values(params, "base_"));
            return quoteSaved(
                    http, response, flash, request, "Zapisano wycenę. Wybierz godzinę do zaproponowania klientowi.");
        } catch (IllegalArgumentException ex) {
            response.setStatus(422);
            model.addAttribute("message", ex.getMessage());
            return "records/error";
        }
    }

    @GetMapping("/online/{id}/quote")
    String editor(@PathVariable long id, Model model, RedirectAttributes flash) {
        try {
            model.addAttribute("editor", online.editor(id));
            model.addAttribute("id", id);
            return "online/quote";
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
            return "redirect:/online#reservations";
        }
    }

    @PostMapping("/online/{id}/place")
    String place(
            HttpServletRequest http,
            @PathVariable long id,
            @RequestParam(required = false) String address,
            @RequestParam long area,
            @RequestParam(required = false) String oldAddress,
            @RequestParam long oldArea,
            RedirectAttributes flash,
            Model model,
            HttpServletResponse response) {
        try {
            online.place(id, address, area, oldAddress, oldArea);
            return quoteSaved(
                    http, response, flash, id, "Zapisano miejsce wizyty. Godziny odpowiadają wybranej dzielnicy.");
        } catch (IllegalArgumentException ex) {
            response.setStatus(422);
            model.addAttribute("message", ex.getMessage());
            return "records/error";
        }
    }

    @PostMapping("/online/{id}/restore")
    String restore(@PathVariable long id, RedirectAttributes flash) {
        try {
            online.restore(id);
            flash.addFlashAttribute("message", "Przywrócono do nowych zgłoszeń.");
            flash.addFlashAttribute("noticeAt", "request-" + id);
            return "redirect:" + card(id);
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
            return "redirect:/online?archive=true";
        }
    }

    @PostMapping("/online/{id}/quote")
    String saveQuote(
            HttpServletRequest http,
            @PathVariable long id,
            @RequestParam int revision,
            @RequestParam Map<String, String> params,
            RedirectAttributes flash,
            Model model,
            HttpServletResponse response) {
        try {
            online.saveOffer(
                    id, revision, values(params, "amount_"), values(params, "change_"), values(params, "base_"));
            return quoteSaved(http, response, flash, id, "Zapisano wycenę. Sprawdź termin i skopiuj wiadomość.");
        } catch (IllegalArgumentException ex) {
            response.setStatus(422);
            model.addAttribute("message", ex.getMessage());
            return "records/error";
        }
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private ContactImport contactImport;

    @GetMapping("/online")
    String inbox(
            @RequestParam(defaultValue = "false") boolean archive,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(required = false) Long open,
            Model m) {
        page = Math.max(0, page);
        var contacts = online.contacts(archive, page);
        m.addAttribute("contacts", contacts.stream().limit(10).toList());
        m.addAttribute("page", page);
        m.addAttribute("hasNext", contacts.size() > 10);
        m.addAttribute("archive", archive);
        m.addAttribute("syncEnabled", contactImport != null);
        m.addAttribute("syncError", contactImport != null && contactImport.unavailable());
        m.addAttribute("converted", archive ? online.converted(contacts) : Map.of());
        if (archive) {
            m.addAttribute("declined", online.declined());
            return "online/inbox";
        }
        m.addAttribute("acquisitionSources", pl.nclean.crm.records.CustomerAcquisitionSource.LABELS);
        m.addAttribute("areas", calendar.districts());
        m.addAttribute("publicOpen", online.publicOpen());
        var inbox = online.inbox(open);
        var routing = online.routing();
        m.addAttribute("routing", routing);
        m.addAttribute("pairs", online.pairs(routing));
        m.addAttribute("nearDiscount", Offer.NEAR_DISCOUNT);
        m.addAttribute("minimumOrder", Offer.MINIMUM);
        m.addAttribute("requests", inbox.requests());
        m.addAttribute("hours", inbox.hours());
        m.addAttribute(
                "nothingFree",
                inbox.hours().stream().anyMatch(OnlineService.Hours::enabled)
                        && online.firstFree().isEmpty());
        return "online/inbox";
    }

    @PostMapping("/online/contact/{id}")
    String updateContact(
            @PathVariable UUID id,
            @RequestParam int revision,
            @RequestParam String state,
            @RequestParam(defaultValue = "0") int page,
            RedirectAttributes flash) {
        boolean changed = online.contactState(id, revision, state);
        String at = !changed || state.equals("CLOSED") ? "contacts" : "contact-" + id;
        flash.addFlashAttribute("noticeAt", at);
        if (!changed)
            flash.addFlashAttribute("error", "Status zmienił się lub zgłoszenie nie istnieje. Sprawdź listę.");
        else
            flash.addFlashAttribute(
                    "message",
                    switch (state) {
                        case "CLOSED" -> "Zapytanie przeniesiono do archiwum.";
                        case "AWAITING_REPLY" -> "Oznaczono jako oczekujące na odpowiedź.";
                        default -> "Przywrócono do nowych zapytań.";
                    });
        return "redirect:/online" + (page > 0 ? "?page=" + page : "") + "#" + at;
    }

    @GetMapping("/online/{id}/photo")
    @ResponseBody
    ResponseEntity<byte[]> image(@PathVariable long id) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.IMAGE_JPEG)
                .body(online.photo(id));
    }

    @PostMapping("/online/routing")
    String routing(
            @RequestParam int travel,
            @RequestParam int setup,
            @RequestParam int pack,
            @RequestParam long version,
            @RequestParam(required = false) List<String> links,
            RedirectAttributes flash,
            Model model,
            HttpServletResponse response) {
        try {
            online.configure(travel, setup, pack, version, links == null ? List.of() : links);
            flash.addFlashAttribute("message", "Zapisano ustawienia dojazdów. Umówione wizyty pozostały bez zmian.");
            flash.addFlashAttribute("noticeAt", "reservations");
            return "redirect:/online#reservations";
        } catch (IllegalArgumentException ex) {
            response.setStatus(422);
            model.addAttribute("message", ex.getMessage());
            return "records/error";
        }
    }

    @PostMapping("/online/hours")
    String save(@RequestParam Map<String, String> p, RedirectAttributes flash) {
        try {
            online.hours(p);
            flash.addFlashAttribute("message", "Zapisano godziny dostępności.");
        } catch (IllegalArgumentException | DateTimeParseException ex) {
            flash.addFlashAttribute("error", "Sprawdź godziny rozpoczęcia i zakończenia.");
        }
        flash.addFlashAttribute("noticeAt", "reservations");
        return "redirect:/online#reservations";
    }

    @PostMapping("/online/{id}/reply")
    String reply(@PathVariable long id, @RequestParam boolean awaiting, RedirectAttributes flash) {
        try {
            online.awaiting(id, awaiting);
            flash.addFlashAttribute(
                    "message",
                    awaiting
                            ? "Czekasz na odpowiedź klienta. Termin pozostaje wolny."
                            : "Przywrócono do nowych zgłoszeń.");
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
        }
        flash.addFlashAttribute("noticeAt", "request-" + id);
        return "redirect:" + card(id);
    }

    @PostMapping("/online/{id}")
    String decide(
            @PathVariable long id,
            @RequestParam String action,
            @RequestParam(required = false) LocalDateTime time,
            @RequestParam(required = false) BigDecimal price,
            @RequestParam(required = false) Long customerChoice,
            @RequestParam(defaultValue = "UNKNOWN") String source,
            @RequestParam(defaultValue = "0") int revision,
            @RequestParam(defaultValue = "false") boolean nearDiscount,
            RedirectAttributes flash,
            Model model,
            HttpServletResponse response) {
        try {
            if (!Set.of("accept", "decline").contains(action)) throw new IllegalArgumentException("Wybierz działanie.");
            if (action.equals("accept")) {
                var choice =
                        new OnlineService.Acceptance(id, revision, time, price, customerChoice, source, nearDiscount);
                return "redirect:/work/" + online.accept(choice);
            }
            online.decline(id, revision);
            flash.addFlashAttribute("message", "Odrzucono zgłoszenie. Możesz je przywrócić z archiwum.");
            flash.addFlashAttribute("noticeAt", "reservations");
        } catch (IllegalArgumentException ex) {
            response.setStatus(422);
            model.addAttribute("message", ex.getMessage());
            return "records/error";
        }
        return "redirect:/online#reservations";
    }
}
