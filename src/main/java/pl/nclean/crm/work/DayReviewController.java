package pl.nclean.crm.work;

import java.security.Principal;
import java.time.*;
import java.util.*;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import pl.nclean.crm.context.ContextService;
import pl.nclean.crm.dashboard.DashboardService;
import pl.nclean.crm.records.CrmRecords;
import pl.nclean.crm.shared.BusinessDates;
import pl.nclean.crm.shared.FormError;

@Controller
public class DayReviewController {
    private final pl.nclean.crm.records.CompletionDefaults defaults;
    private final DayReviewService service;
    private final WorkService work;
    private final CrmRecords records;
    private final ContextService context;
    private final DashboardService dashboard;

    public DayReviewController(
            pl.nclean.crm.records.CompletionDefaults defaults,
            DayReviewService service,
            WorkService work,
            CrmRecords records,
            ContextService context,
            DashboardService dashboard) {
        this.defaults = defaults;
        this.service = service;
        this.work = work;
        this.records = records;
        this.context = context;
        this.dashboard = dashboard;
    }

    @GetMapping("/day-closeout")
    String page(@RequestParam(required = false) LocalDate date, @RequestParam(required = false) Long order, Model m) {
        var day = date == null ? BusinessDates.today() : date;
        BusinessDates.period(day, "day");
        var review = service.review(day);
        m.addAttribute("review", review);
        m.addAttribute("date", day);
        m.addAttribute("today", BusinessDates.today());
        m.addAttribute("summary", dashboard.summary(day, "day", "actual"));
        if (review.closed() && day.equals(BusinessDates.today())) m.addAttribute("ahead", work.ahead(day));
        m.addAttribute(
                "firstIncompleteOrder",
                review.orders().stream()
                        .filter(o -> !Boolean.TRUE.equals(o.get("complete")))
                        .findFirst()
                        .orElse(null));
        if (order != null && review.orders().stream().noneMatch(o -> ((Number) o.get("id")).longValue() == order))
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Wizyta nie należy do tego dnia lub nie istnieje.");
        var chosen = review.orders().stream()
                .filter(o -> order != null && ((Number) o.get("id")).longValue() == order)
                .findFirst()
                .orElseGet(() -> review.orders().stream()
                        .filter(o -> !Boolean.TRUE.equals(o.get("complete")))
                        .findFirst()
                        .orElse(null));
        if (chosen != null) {
            m.addAttribute(
                    "skipTo",
                    review.orders().stream()
                            .filter(row -> !Boolean.TRUE.equals(row.get("complete"))
                                    && !row.get("id").equals(chosen.get("id")))
                            .map(row -> row.get("id"))
                            .findFirst()
                            .orElse(null));
        }
        if (chosen != null) {
            long id = ((Number) chosen.get("id")).longValue();
            var items = records.items(id);
            var visit = work.order(id);
            var forecasts = records.chemicals(id);
            var actuals = records.actuals(id);
            m.addAttribute("visitResult", VisitResult.calculate(visit, items, forecasts, actuals));
            m.addAttribute("timeHint", defaults.time(id));
            m.addAttribute("forecastHints", records.forecastHints(forecasts));
            m.addAttribute("withoutStandard", records.withoutStandard(id));
            m.addAttribute("order", visit);
            m.addAttribute("items", items);
            m.addAttribute("chemicals", records.materialsForBooking(id));
            m.addAttribute("actualFields", records.actualFields(Map.of(id, items), forecasts, actuals));
            m.addAttribute("photos", context.photos(id));
            m.addAttribute("photoTime", context.time(id));
            m.addAttribute("photoToken", UUID.randomUUID());
        }
        return "work/closeout";
    }

    @PostMapping("/day-closeout/{id}")
    @ResponseBody
    ResponseEntity<?> save(
            @PathVariable long id,
            @RequestParam LocalDate date,
            @RequestParam Map<String, String> p,
            Principal actor,
            jakarta.servlet.http.HttpServletRequest request) {
        try {
            service.save(id, date, p, actor.getName());
            String destination = switch (p.getOrDefault("return_to", "day")) {
                case "today" -> "/today?date=" + date + "&saved=" + id;
                case "order" -> "/work/" + id + "?saved=1";
                default -> nextReview(date, id);
            };
            return ResponseEntity.ok(Map.of(
                    "url",
                    request.getContextPath() + destination,
                    "motion",
                    "DONE".equals(p.get("outcome")) ? "completed" : "updated",
                    "id",
                    id));
        } catch (CrmRecords.ScheduleConflict conflict) {
            return ResponseEntity.badRequest().body(conflict.response());
        } catch (IllegalArgumentException | DateTimeException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", FormError.message(ex)));
        }
    }

    @ExceptionHandler({IllegalArgumentException.class, DateTimeException.class})
    @ResponseStatus(org.springframework.http.HttpStatus.BAD_REQUEST)
    String invalid(Exception ex, Model m) {
        m.addAttribute("message", FormError.message(ex, "Sprawdź dzień."));
        return "records/error";
    }

    private String nextReview(LocalDate date, long id) {
        var review = service.review(date);
        String url = "/day-closeout?date=" + date + "&saved=1";
        if (review.complete() == review.orders().size()) return url + "#day-finish";
        var next = review.orders().stream()
                .filter(o -> !Boolean.TRUE.equals(o.get("complete")))
                .map(o -> ((Number) o.get("id")).longValue())
                .filter(other -> other != id)
                .findFirst()
                .orElse(id);
        return url + "&order=" + next + "#current-review";
    }

    @PostMapping("/day-closeout/close")
    @ResponseBody
    ResponseEntity<?> close(
            @RequestParam LocalDate date,
            @RequestParam String fingerprint,
            Principal actor,
            jakarta.servlet.http.HttpServletRequest request) {
        try {
            service.close(date, fingerprint, actor.getName());
            return ResponseEntity.ok(Map.of(
                    "url",
                    request.getContextPath() + "/day-closeout?date=" + date + "&closed=1",
                    "motion",
                    "day",
                    "id",
                    0));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", FormError.message(ex)));
        }
    }
}
