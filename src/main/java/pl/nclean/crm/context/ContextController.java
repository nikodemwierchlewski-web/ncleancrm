package pl.nclean.crm.context;

import java.security.Principal;
import java.time.*;
import java.util.*;
import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import pl.nclean.crm.shared.BusinessDates;
import pl.nclean.crm.shared.FormError;

@Controller
public class ContextController {
    private final ContextService context;

    public ContextController(ContextService context) {
        this.context = context;
    }

    @GetMapping("/search")
    String search(@RequestParam(defaultValue = "") String q, Model m) {
        m.addAttribute("query", q);
        m.addAttribute("results", context.search(q));
        return "context/search";
    }

    @GetMapping("/callbacks")
    String callbacks(@RequestParam(defaultValue = "0") int page, Model m) {
        int total = context.dueCount(), last = Math.max(0, total - 1) / ContextService.CALLBACKS_ON_PAGE;
        // Zapisany kontakt znika z listy, więc ostatnia strona mogła się właśnie opróżnić.
        page = Math.min(page, last);
        var customers = context.callbacks(page);
        var tokens = new HashMap<Long, UUID>();
        customers.forEach(c -> tokens.put((Long) c.get("id"), UUID.randomUUID()));
        m.addAttribute("customers", customers);
        m.addAttribute("total", total);
        m.addAttribute("page", page);
        m.addAttribute("hasNext", page < last);
        m.addAttribute("contactTokens", tokens);
        m.addAttribute("intervals", context.intervals());
        m.addAttribute("tomorrow", BusinessDates.today().plusDays(1));
        m.addAttribute("next", BusinessDates.today().plusMonths(1));
        return "context/callbacks";
    }

    @PostMapping("/callbacks/service/{id}")
    String interval(@PathVariable long id, @RequestParam int previous, @RequestParam int months) {
        context.interval(id, previous, months);
        return "redirect:/callbacks?settings=1";
    }

    @PostMapping("/callbacks/{id}")
    String contact(
            @PathVariable long id,
            @RequestParam long version,
            @RequestParam UUID token,
            @RequestParam(required = false) LocalDate next,
            @RequestParam(defaultValue = "") String note,
            @RequestParam(defaultValue = "CONTACT") String outcome,
            @RequestParam(defaultValue = "false") boolean card,
            @RequestParam(defaultValue = "0") int delay,
            @RequestParam(defaultValue = "false") boolean fromToday,
            @RequestParam(defaultValue = "0") int page) {
        if (delay != 0) {
            if (!Set.of(1, 7, 30).contains(delay)) throw new IllegalArgumentException("Sprawdź termin.");
            next = BusinessDates.today().plusDays(delay);
            outcome = "SNOOZE";
        }
        context.contact(id, version, token, next, note, outcome);
        if (fromToday) return "redirect:/today?queueResult=postponed#today-actions";
        return card
                ? "redirect:/customers/" + id + "?contactSaved=1"
                : "redirect:/callbacks?saved=1" + (page > 0 ? "&page=" + page : "");
    }

    @PostMapping("/work/{id}/photos")
    @ResponseBody
    ResponseEntity<Map<String, Object>> upload(
            @PathVariable long id,
            @RequestParam String stage,
            @RequestParam UUID token,
            @RequestParam MultipartFile image,
            @RequestParam long version,
            Principal actor) {
        try {
            var photo = context.upload(id, stage, token, image, actor.getName(), version);
            return ResponseEntity.ok(Map.of("id", photo, "saved", true, "version", version + 1));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", FormError.message(ex)));
        }
    }

    @PostMapping("/work/{id}/photos/{photo}/delete")
    String delete(@PathVariable long id, @PathVariable UUID photo, Principal actor) {
        context.delete(id, photo, actor.getName());
        return "redirect:/work/" + id + "#photos";
    }

    @PostMapping("/work/{id}/photo-time")
    @ResponseBody
    ResponseEntity<Map<String, Object>> manual(
            @PathVariable long id,
            @RequestParam long version,
            @RequestParam String start,
            @RequestParam String end,
            Principal actor) {
        try {
            return ResponseEntity.ok(Map.of(
                    "version",
                    context.manualTime(
                            id, version, LocalDateTime.parse(start), LocalDateTime.parse(end), actor.getName())));
        } catch (IllegalArgumentException | DateTimeException ex) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Sprawdź godziny, datę i wersję zlecenia. " + FormError.message(ex)));
        }
    }

    @ExceptionHandler({IllegalArgumentException.class, DateTimeException.class})
    @ResponseBody
    ResponseEntity<Map<String, String>> invalid(Exception ex) {
        return ResponseEntity.badRequest().body(Map.of("error", FormError.message(ex)));
    }

    @GetMapping("/photos/{id}")
    ResponseEntity<byte[]> image(@PathVariable UUID id) {
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Disposition", "inline; filename=service-" + id + ".jpg")
                .body(context.image(id));
    }
}
