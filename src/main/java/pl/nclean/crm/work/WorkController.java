package pl.nclean.crm.work;

import jakarta.servlet.http.HttpServletResponse;
import java.math.BigDecimal;
import java.security.Principal;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import pl.nclean.crm.records.*;
import pl.nclean.crm.shared.BusinessDates;
import pl.nclean.crm.shared.DecimalInput;
import pl.nclean.crm.shared.FormError;

@Controller
public class WorkController {
    private final pl.nclean.crm.records.CompletionDefaults defaults;
    private final pl.nclean.crm.context.ContextService context;
    private final pl.nclean.crm.costs.EquipmentUsageService equipmentUsage;
    private final WorkService work;
    private final CrmRecords records;
    private final AftercareService followup;
    private final pl.nclean.crm.privacy.DataErasure erasure;

    public WorkController(
            pl.nclean.crm.privacy.DataErasure erasure,
            AftercareService followup,
            pl.nclean.crm.records.CompletionDefaults defaults,
            WorkService work,
            CrmRecords records,
            pl.nclean.crm.context.ContextService context,
            pl.nclean.crm.costs.EquipmentUsageService equipmentUsage) {
        this.erasure = erasure;
        this.followup = followup;
        this.defaults = defaults;
        this.equipmentUsage = equipmentUsage;
        this.context = context;
        this.work = work;
        this.records = records;
    }

    private String panel(long id, Model m) {
        var order = work.order(id);
        m.addAttribute("timerSeconds", WorkService.timerSeconds(order));
        m.addAttribute("visitDistricts", records.visitDistricts());
        var items = records.items(id);
        if ("DONE".equals(order.get("status")) && !Boolean.TRUE.equals(order.get("historical")))
            m.addAttribute("aftercare", followup.panel(id, (Long) order.get("customer_id")));
        var forecasts = records.chemicals(id);
        var actuals = records.actuals(id);
        m.addAttribute("visitResult", VisitResult.calculate(order, items, forecasts, actuals));
        m.addAttribute("today", BusinessDates.today());
        m.addAttribute(
                "customerNotes",
                order.get("customer_id") == null
                        ? ""
                        : records.customer(((Number) order.get("customer_id")).longValue())
                                .get("notes"));
        m.addAttribute("equipmentJob", equipmentUsage.job(id));
        m.addAttribute("returnToOrder", true);
        m.addAttribute("timeHint", defaults.time(id));
        m.addAttribute("forecastHints", records.forecastHints(forecasts));
        m.addAttribute("withoutStandard", records.withoutStandard(id));
        m.addAttribute("photos", context.photos(id));
        m.addAttribute("photoTime", context.time(id));
        m.addAttribute("photoToken", UUID.randomUUID());
        m.addAttribute("order", order);
        m.addAttribute("navigation", Navigation.destination((String) order.get("address")));
        m.addAttribute("date", order.get("day"));
        m.addAttribute("items", items);
        m.addAttribute("chemicals", records.materialsForBooking(id));
        var fields = records.actualFields(Map.of(id, items), forecasts, actuals);
        m.addAttribute("fields", fields.getOrDefault(id + ":0", Map.of()));
        m.addAttribute("actualFields", fields);
        m.addAttribute("payments", work.payments(id));
        m.addAttribute("audit", work.history(id));
        m.addAttribute("chemistryHistory", work.chemistryHistory(id));
        m.addAttribute("today", BusinessDates.today());
        return "work/order";
    }

    @GetMapping("/work/{id}")
    String order(
            @PathVariable long id,
            @RequestParam(defaultValue = "false") boolean finish,
            @RequestParam(defaultValue = "false") boolean move,
            @RequestParam(defaultValue = "order") String return_to,
            @RequestParam(defaultValue = "") String camera,
            Model m) {
        String view = panel(id, m);
        var order = (java.util.Map<?, ?>) m.getAttribute("order");
        m.addAttribute("completionReturn", "today".equals(return_to) ? "today" : "order");
        if (Set.of("BEFORE", "AFTER").contains(camera)) m.addAttribute("camera", camera);
        if (move && "PLANNED".equals(order.get("status"))) m.addAttribute("completionOutcome", "MOVED");
        if (finish
                && "PLANNED".equals(order.get("status"))
                && !LocalDate.parse(Objects.toString(order.get("day"))).isAfter(BusinessDates.today()))
            m.addAttribute("completionOutcome", "DONE");
        return view;
    }

    @PostMapping("/work/{id}/address")
    String address(
            @PathVariable long id,
            @RequestParam long version,
            @RequestParam String address,
            @RequestParam(required = false) Long district,
            @RequestParam(required = false) String phone,
            @RequestParam(required = false) String note,
            Principal actor,
            Model model,
            HttpServletResponse response) {
        try {
            records.updateVisitContact(id, version, address, phone, note, actor.getName(), district);
            return "redirect:/work/" + id + "?contactSaved=1";
        } catch (IllegalArgumentException ex) {
            response.setStatus(400);
            model.addAttribute("error", FormError.message(ex));
            model.addAttribute("addressDraft", address);
            model.addAttribute("phoneDraft", phone);
            model.addAttribute("noteDraft", note);
            return panel(id, model);
        }
    }

    @PostMapping("/work/{id}/timer")
    String timer(
            @PathVariable long id,
            @RequestParam long version,
            @RequestParam String action,
            @RequestParam(defaultValue = "order") String return_to,
            @RequestParam(defaultValue = "false") boolean field,
            Principal actor,
            Model m,
            HttpServletResponse response) {
        try {
            if (!Set.of("start", "stop").contains(action))
                throw new IllegalArgumentException("Wybierz rozpoczęcie lub zakończenie pomiaru.");
            work.timer(id, version, action.equals("start"), actor.getName());
            return "today".equals(return_to)
                    ? "redirect:/today"
                    : "redirect:/work/" + id
                            + (field && action.equals("start") ? "?return_to=today&camera=BEFORE" : "");
        } catch (IllegalArgumentException ex) {
            response.setStatus(400);
            m.addAttribute("error", FormError.message(ex));
            return panel(id, m);
        }
    }

    @PostMapping("/work/{id}/complete")
    String complete(
            @PathVariable long id,
            @RequestParam Map<String, String> p,
            Principal actor,
            Model m,
            HttpServletResponse response,
            org.springframework.web.servlet.mvc.support.RedirectAttributes redirect) {
        try {
            var prices = new LinkedHashMap<Integer, BigDecimal>();
            var times = new LinkedHashMap<Integer, Integer>();
            var measurements = new ArrayList<WorkService.Measurement>();
            for (var item : records.items(id)) {
                int pos = ((Number) item.get("position")).intValue();
                String price = p.get("amount_" + pos), time = p.get("time_" + pos);
                if (price != null && !price.isBlank()) prices.put(pos, WorkService.money(price));
                if (time != null && !time.isBlank()) times.put(pos, WorkService.minutes(time));
                if (p.containsKey("confirm_" + pos)) {
                    var values = new LinkedHashMap<Long, BigDecimal>();
                    String prefix = "usage_" + pos + "_";
                    p.forEach((key, value) -> {
                        if (key.startsWith(prefix) && !value.isBlank())
                            values.put(
                                    Long.valueOf(key.substring(prefix.length())),
                                    DecimalInput.parse(value, 3, new BigDecimal("99999999999.999"), false));
                    });
                    measurements.add(
                            new WorkService.Measurement(pos, Long.parseLong(p.get("actualVersion_" + pos)), values));
                }
            }
            work.complete(
                    id,
                    Long.parseLong(p.get("version")),
                    p.get("final_total"),
                    p.get("minutes"),
                    p.getOrDefault("note", ""),
                    prices,
                    times,
                    measurements,
                    actor.getName());
            redirect.addFlashAttribute("tycoonSignal", Map.of("kind", "completed", "id", id));
            return "redirect:/work/" + id + "?saved=1";
        } catch (IllegalArgumentException ex) {
            response.setStatus(400);
            m.addAttribute("error", FormError.message(ex));
            m.addAttribute("posted", p);
            return panel(id, m);
        }
    }
    /** Old browser tabs must not silently create a second settlement ledger. */
    @PostMapping({"/work/{id}/payments", "/work/{id}/payments/{payment}/reverse"})
    @ResponseStatus(org.springframework.http.HttpStatus.GONE)
    String retiredPayments(@PathVariable long id, Model m) {
        m.addAttribute(
                "error",
                "Osobne wpłaty zostały wyłączone. Wykonane zlecenie oznacza zapłaconą kwotę końcową. Dawne wpłaty pozostają w archiwum.");
        return panel(id, m);
    }

    @PostMapping("/work/{id}/aftercare")
    String followup(
            @PathVariable long id,
            @RequestParam long version,
            @RequestParam AftercareService.Kind kind,
            @RequestParam UUID confirmation,
            @RequestParam boolean undo) {
        boolean changed = followup.record(id, version, kind, confirmation, undo);
        return "redirect:/work/" + id + "?followup=" + (changed ? (undo ? "undone" : "saved") : "stale") + "#aftercare";
    }

    @GetMapping("/customers/{id}")
    String customer(@PathVariable long id, Model m) {
        var customer = records.customer(id);
        m.addAttribute("followups", followup.history(id));
        if (customer.get("erased_at") == null) m.addAttribute("eraseBlocked", erasure.blocked(id));
        m.addAttribute("contacts", context.contacts(id));
        m.addAttribute("contactToken", UUID.randomUUID());
        m.addAttribute("contactTomorrow", BusinessDates.today().plusDays(1));
        m.addAttribute("person", customer);
        m.addAttribute("orders", records.bookings(null, id));
        return "work/customer";
    }

    @ExceptionHandler({IllegalArgumentException.class, DateTimeException.class})
    @ResponseStatus(org.springframework.http.HttpStatus.BAD_REQUEST)
    String invalid(Model m) {
        m.addAttribute("message", "Sprawdź datę i parametry zlecenia.");
        return "records/error";
    }
}
