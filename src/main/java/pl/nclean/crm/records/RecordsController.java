package pl.nclean.crm.records;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import pl.nclean.crm.shared.DecimalInput;
import pl.nclean.crm.shared.FormError;

@Controller
public class RecordsController {
    private final CrmRecords data;
    private final ChemistryService chemistry;
    private final ActualUsageService actualUsage;
    private final LastVisitNotes lastVisitNotes;

    public RecordsController(
            CrmRecords data,
            ChemistryService chemistry,
            ActualUsageService actualUsage,
            LastVisitNotes lastVisitNotes) {
        this.lastVisitNotes = lastVisitNotes;
        this.data = data;
        this.chemistry = chemistry;
        this.actualUsage = actualUsage;
    }

    static Long id(Map<String, String> p, String key) {
        String v = p.get(key);
        return v == null || v.isBlank() ? null : Long.valueOf(v);
    }

    static long version(Map<String, String> p) {
        return Long.parseLong(p.getOrDefault("version", "0"));
    }

    void common(Model m) {
        m.addAttribute("frequentServices", data.frequentServices());
        m.addAttribute("visitDistricts", data.visitDistricts());
        m.addAttribute("categories", data.categories());
        m.addAttribute("services", data.services());
        m.addAttribute("chemicals", data.materials());
        m.addAttribute("recipes", data.recipes());
        m.addAttribute("standardCosts", data.standardCosts());
        m.addAttribute("usageSuggestions", actualUsage.suggestions());
    }

    @GetMapping("/customers")
    String customers(
            @RequestParam(defaultValue = "") String query, @RequestParam(defaultValue = "0") int page, Model m) {
        if (query.length() > 120) throw new IllegalArgumentException("Szukaj po nazwie lub telefonie — do 120 znaków.");
        var rows = data.customerPage(query, page, false);
        m.addAttribute("hasNext", rows.size() > 25);
        m.addAttribute("page", page);
        m.addAttribute("customers", rows.stream().limit(25).toList());
        m.addAttribute("query", query);
        return "records/customers";
    }

    @PostMapping("/customers/search")
    String search(@RequestParam String query, Model m) {
        if (query.length() > 120) throw new IllegalArgumentException("Szukaj po nazwie lub telefonie — do 120 znaków.");
        return "redirect:/customers?query="
                + java.net.URLEncoder.encode(query, java.nio.charset.StandardCharsets.UTF_8);
    }

    @PostMapping("/customers/lookup")
    @ResponseBody
    List<Map<String, Object>> lookup(@RequestParam String query) {
        return choices(data.customerPage(query, 0, true));
    }

    @PostMapping("/customers/same-phone")
    @ResponseBody
    List<Map<String, Object>> samePhone(@RequestParam String phone) {
        return choices(data.customersWithPhone(phone));
    }

    private List<Map<String, Object>> choices(List<Map<String, Object>> people) {
        var ids = people.stream().map(p -> ((Number) p.get("id")).longValue()).toList();
        var notes = lastVisitNotes.latest(ids);
        var districts = lastVisitNotes.districts(ids);
        var none = new LastVisitNotes.Note("", "");
        return people.stream()
                .map(p -> {
                    var choice = new LinkedHashMap<String, Object>();
                    for (String field :
                            List.of("id", "active", "name", "phone", "address", "customer_type", "version", "notes"))
                        choice.put(field, p.get(field));
                    long id = ((Number) p.get("id")).longValue();
                    var last = notes.getOrDefault(id, none);
                    choice.put("lastNote", last.text());
                    choice.put("lastVisit", last.visit());
                    choice.put("district", districts.get(id));
                    return (Map<String, Object>) choice;
                })
                .toList();
    }

    @GetMapping("/customers/{id}/edit")
    String customerEditor(@PathVariable long id, Model m) {
        m.addAttribute("person", data.customer(id));
        return "records/customer-editor";
    }

    @PostMapping("/customers")
    String customer(@RequestParam Map<String, String> p, Model m, jakarta.servlet.http.HttpServletResponse response) {
        try {
            if (p.containsKey("edit_contact") && id(p, "id") == null)
                throw new IllegalArgumentException("Wybierz istniejącego klienta.");
            long saved = data.saveCustomerProfile(new CustomerProfileCommand(
                    id(p, "id"),
                    version(p),
                    p.get("name"),
                    p.get("phone"),
                    p.get("address"),
                    p.get("notes"),
                    p.containsKey("active"),
                    p.containsKey("source"),
                    p.get("source"),
                    p.get("referral_note"),
                    p.get("customer_type")));
            return p.containsKey("edit_contact") ? "redirect:/customers/" + saved + "?saved=1" : "redirect:/customers";
        } catch (IllegalArgumentException | DataIntegrityViolationException ex) {
            if (!p.containsKey("edit_contact")) throw ex;
            if (id(p, "id") == null) throw ex;
            response.setStatus(400);
            var person = new LinkedHashMap<String, Object>(data.customer(id(p, "id")));
            person.putAll(p);
            person.put("active", p.containsKey("active"));
            m.addAttribute("person", person);
            m.addAttribute(
                    "error",
                    ex instanceof DataIntegrityViolationException
                            ? "Nie udało się zapisać. Sprawdź dane klienta."
                            : FormError.message(ex));
            return "records/customer-editor";
        }
    }

    @GetMapping("/more")
    String more(
            @org.springframework.beans.factory.annotation.Value("${crm.cms.enabled:false}") boolean cms,
            org.springframework.ui.Model model) {
        model.addAttribute("cmsEnabled", cms);
        return "settings/more";
    }

    @GetMapping("/settings")
    String settings(
            @org.springframework.beans.factory.annotation.Value("${crm.backup.directory:}${crm.backup.marks:}")
                    String copies,
            Model m) {
        m.addAttribute("copies", !copies.isBlank());
        return "settings/index";
    }

    @GetMapping("/settings/services")
    String services(Model m) {
        common(m);
        m.addAttribute("removedCatalogue", data.removedCatalogue());
        return "records/services";
    }

    @PostMapping("/settings/services/chemicals")
    String chemical(@RequestParam Map<String, String> p) {
        chemistry.saveMaterial(
                id(p, "id"),
                version(p),
                p.get("name"),
                p.get("packageUnit"),
                p.get("packageQuantity"),
                p.get("packagePrice"));
        return "redirect:/settings/services";
    }

    @PostMapping("/settings/services/{id}/chemistry")
    String recipe(@PathVariable long id, @RequestParam Map<String, String> p) {
        var quantities = new LinkedHashMap<Long, BigDecimal>();
        p.forEach((key, value) -> {
            if (key.startsWith("standard_") && !value.isBlank()) {
                var q = ChemistryService.quantity(value, false);
                if (q.signum() > 0) quantities.put(Long.valueOf(key.substring(9)), q);
            }
        });
        chemistry.saveRecipe(id, version(p), p.containsKey("defined"), quantities);
        return "redirect:/settings/services";
    }

    @PostMapping("/settings/services/{id}/suggestion")
    String applySuggestion(@PathVariable long id, @RequestParam Map<String, String> p) {
        actualUsage.apply(id, Long.parseLong(FormError.required(p, "chemical")), version(p));
        return "redirect:/settings/services";
    }

    @PostMapping(value = "/orders/{id}/items/{position}/actual", produces = "application/json")
    @ResponseBody
    Map<String, Boolean> actual(
            @PathVariable long id,
            @PathVariable int position,
            @RequestParam Map<String, String> p,
            java.security.Principal actor) {
        var amounts = new LinkedHashMap<Long, BigDecimal>();
        p.forEach((key, value) -> {
            if (key.startsWith("actual_") && !value.isBlank())
                amounts.put(Long.valueOf(key.substring(7)), ChemistryService.quantity(value, false));
        });
        actualUsage.record(id, position, version(p), amounts, actor.getName());
        return Map.of("saved", true);
    }

    @PostMapping("/settings/services/category")
    String category(@RequestParam Map<String, String> p) {
        data.category(id(p, "id"), p.get("name"));
        return "redirect:/settings/services";
    }

    @PostMapping("/settings/services")
    String service(@RequestParam Map<String, String> p) {
        data.service(
                id(p, "id"),
                version(p),
                Long.parseLong(p.get("category")),
                p.get("name"),
                p.get("unit"),
                p.get("price"),
                Integer.parseInt(p.get("minutes")),
                p.containsKey("active"));
        return "redirect:/settings/services";
    }

    record DayPlan(String holiday, List<Map<String, Object>> visits) {}
    /** Existing visits of a day, so that the booking form can show free hours. */
    @GetMapping(value = "/orders/day", produces = "application/json")
    @ResponseBody
    DayPlan dayPlan(@RequestParam LocalDate day) {
        return new DayPlan(
                pl.nclean.crm.shared.PolishHolidays.name(day),
                data.bookings(day, null).stream()
                        .filter(b -> !"CANCELLED".equals(b.get("status")))
                        .map(b -> Map.<String, Object>of(
                                "starts",
                                b.get("starts").toString().substring(0, 5),
                                "name",
                                b.get("customer_name"),
                                "address",
                                b.get("address")))
                        .toList());
    }

    @GetMapping("/orders")
    String orders(@RequestParam Map<String, String> p, Model m) {
        common(m);
        m.addAttribute("bookingHistory", "true".equals(p.get("history")));
        m.addAttribute("bookingOrigin", p.getOrDefault("origin", "orders"));
        m.addAttribute("removedOrders", data.removedBookings());
        String chosen = p.get("day");
        LocalDate day = chosen == null || chosen.isBlank() ? null : LocalDate.parse(chosen);
        int page = Integer.parseInt(p.getOrDefault("page", "0"));
        var found = data.bookingPage(day, id(p, "customer"), page);
        var orders = found.stream().limit(25).toList();
        m.addAttribute("orders", orders);
        m.addAttribute("page", page);
        m.addAttribute("hasNext", found.size() > 25);
        m.addAttribute("filterDay", day);
        m.addAttribute("filterCustomer", id(p, "customer"));
        var ids = orders.stream().map(o -> ((Number) o.get("id")).longValue()).toList();
        var lines = data.bookingRows("items", ids).stream()
                .collect(java.util.stream.Collectors.groupingBy(o -> ((Number) o.get("booking_id")).longValue()));
        m.addAttribute("lines", lines);
        var chemicalLines = data.bookingRows("chemicals", ids).stream()
                .collect(java.util.stream.Collectors.groupingBy(o -> ((Number) o.get("booking_id")).longValue()));
        ids.forEach(id -> {
            lines.computeIfAbsent(id, k -> new ArrayList<>());
            chemicalLines.computeIfAbsent(id, k -> new ArrayList<>());
        });
        m.addAttribute("bookingChemicals", chemicalLines);
        var actualRows = data.bookingRows("actuals", ids);
        m.addAttribute("actualRows", actualRows);
        m.addAttribute(
                "actualFields",
                data.actualFields(
                        lines,
                        chemicalLines.values().stream().flatMap(List::stream).toList(),
                        actualRows));
        if (p.containsKey("forCustomer") && !p.containsKey("repeat")) {
            var person = data.customer(Long.parseLong(p.get("forCustomer")));
            if (!Boolean.TRUE.equals(person.get("active")))
                throw new IllegalArgumentException("Klient jest nieaktywny.");
            m.addAttribute("bookingOrigin", "customer");
            m.addAttribute("repeatPerson", person);
            m.addAttribute("repeatAddress", person.get("address"));
            m.addAttribute(
                    "repeatDistrict",
                    lastVisitNotes
                            .districts(List.of(((Number) person.get("id")).longValue()))
                            .get(((Number) person.get("id")).longValue()));
            m.addAttribute("repeatItems", java.util.List.of());
        }
        if (p.containsKey("repeat")) {
            long source = Long.parseLong(p.get("repeat"));
            var previous = data.booking(source);
            if (previous.get("customer_id") == null)
                throw new IllegalArgumentException(
                        "Najpierw wybierz klienta dla nowego zlecenia. Wpis historyczny nie ma kontaktu.");
            var person = data.customer(((Number) previous.get("customer_id")).longValue());
            if (!Boolean.TRUE.equals(person.get("active")))
                throw new IllegalArgumentException("Klient jest nieaktywny.");
            m.addAttribute("bookingOrigin", "customer");
            m.addAttribute("repeatPerson", person);
            long customer = ((Number) person.get("id")).longValue();
            m.addAttribute(
                    "repeatNote", lastVisitNotes.latest(List.of(customer)).get(customer));
            m.addAttribute("repeatAddress", previous.get("address"));
            m.addAttribute("repeatDistrict", previous.get("route_district_id"));
            m.addAttribute("repeatItems", data.items(source));
        }
        m.addAttribute("day", day == null ? LocalDate.now(ZoneId.of("Europe/Warsaw")) : day);
        m.addAttribute("token", UUID.randomUUID());
        return "records/orders";
    }

    @PostMapping("/orders")
    String book(
            @RequestParam Map<String, String> p,
            org.springframework.web.servlet.mvc.support.RedirectAttributes redirect) {
        long id = createBooking(p);
        redirect.addFlashAttribute("tycoonSignal", Map.of("kind", "booked", "id", id));
        return p.containsKey("origin") || "history".equals(p.get("after_save"))
                ? "redirect:" + bookingDestination(p, id)
                : "redirect:/orders?day=" + p.get("day");
    }

    private String bookingDestination(Map<String, String> p, long id) {
        var booking = data.booking(id);
        return pl.nclean.crm.ui.BookingReturn.destination(
                p, id, booking.get("customer_id") == null ? null : ((Number) booking.get("customer_id")).longValue());
    }

    private long createBooking(Map<String, String> p) {
        var quantities = new LinkedHashMap<Long, BigDecimal>();
        p.forEach((key, value) -> {
            if (key.startsWith("qty_") && !value.isBlank()) {
                var q = DecimalInput.number(value);
                if (q.signum() != 0) quantities.put(Long.parseLong(key.substring(4)), q);
            }
        });
        var prices = new LinkedHashMap<Long, BigDecimal>();
        var forecasts = new LinkedHashMap<Long, ChemistryService.Forecast>();
        for (var service : quantities.keySet()) {
            if (p.containsKey("price_" + service))
                prices.put(service, CrmRecords.money(FormError.required(p, "price_" + service)));
            if (p.containsKey("forecast_" + service)) {
                String mode = FormError.required(p, "forecast_" + service);
                if (!Set.of("defined", "unknown").contains(mode))
                    throw new IllegalArgumentException("Niepoprawny stan prognozy.");
                var usage = new LinkedHashMap<Long, BigDecimal>();
                String prefix = "chem_" + service + "_";
                p.forEach((key, value) -> {
                    if (key.startsWith(prefix) && !value.isBlank())
                        usage.put(
                                Long.valueOf(key.substring(prefix.length())), ChemistryService.quantity(value, false));
                });
                forecasts.put(service, new ChemistryService.Forecast(mode.equals("defined"), usage));
            }
        }
        return data.book(new NewBooking(
                UUID.fromString(FormError.required(p, "token")),
                LocalDate.parse(FormError.required(p, "day")),
                LocalTime.parse(FormError.required(p, "starts")),
                id(p, "customer"),
                p.get("name"),
                p.get("phone"),
                p.get("address"),
                quantities,
                prices,
                forecasts,
                p.get("source"),
                p.getOrDefault("referral_note", ""),
                p.getOrDefault("note", ""),
                "true".equals(p.get("historical")),
                p.containsKey("customer_type")
                        ? new CustomerType.Choice(CustomerType.parse(p.get("customer_type")), id(p, "customer_version"))
                        : null,
                p.get("history_final_total"),
                id(p, "route_district")));
    }

    @PostMapping(value = "/orders", params = "calendar", produces = "application/json")
    @ResponseBody
    Map<String, Object> calendarBook(
            @RequestParam Map<String, String> p, jakarta.servlet.http.HttpServletRequest request) {
        long id = createBooking(p);
        return Map.of(
                "saved",
                true,
                "id",
                id,
                "motion",
                "booked",
                "url",
                request.getContextPath() + bookingDestination(p, id));
    }

    @PostMapping(value = "/orders/{id}", params = "calendar", produces = "application/json")
    @ResponseBody
    Map<String, Object> calendarUpdate(@PathVariable long id, @RequestParam Map<String, String> p) {
        reschedule(id, p);
        return Map.of("saved", true, "id", id, "motion", p.get("status").equals("DONE") ? "completed" : "updated");
    }

    @PostMapping("/orders/{id}")
    String update(
            @PathVariable long id,
            @RequestParam Map<String, String> p,
            org.springframework.web.servlet.mvc.support.RedirectAttributes redirect) {
        reschedule(id, p);
        redirect.addFlashAttribute(
                "tycoonSignal", Map.of("kind", p.get("status").equals("DONE") ? "completed" : "updated", "id", id));
        return "redirect:/orders?day=" + p.get("day");
    }

    private void reschedule(long id, Map<String, String> p) {
        if ("DONE".equals(p.get("status")) && !"DONE".equals(data.booking(id).get("status"))) {
            throw new IllegalArgumentException("Otwórz realizację i potwierdź kwotę końcową.");
        }
        data.reschedule(
                id,
                version(p),
                LocalDate.parse(FormError.required(p, "day")),
                LocalTime.parse(FormError.required(p, "starts")),
                p.get("status"));
    }

    @ExceptionHandler({IllegalArgumentException.class, DateTimeException.class, DataIntegrityViolationException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Object invalid(Exception ex, Model model, jakarta.servlet.http.HttpServletRequest request) {
        if (ex instanceof CrmRecords.ScheduleConflict conflict && request.getParameter("calendar") != null)
            return org.springframework.http.ResponseEntity.badRequest().body(conflict.response());
        if (ex instanceof pl.nclean.crm.persistence.RequestReplay.Conflict conflict)
            return org.springframework.http.ResponseEntity.status(409)
                    .header("X-Nclean-Replay", conflict.href())
                    .body(Map.of("message", conflict.getMessage(), "href", conflict.href()));
        model.addAttribute(
                "message",
                ex instanceof DataIntegrityViolationException
                        ? "Zapis nie powiódł się. Sprawdź listę przed ponownym dodaniem."
                        : FormError.message(ex));
        if (request.getParameter("calendar") != null)
            return org.springframework.http.ResponseEntity.badRequest()
                    .body(Map.of("message", model.getAttribute("message")));
        return "records/error";
    }
}
