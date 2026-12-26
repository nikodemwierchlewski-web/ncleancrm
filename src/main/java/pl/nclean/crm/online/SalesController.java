package pl.nclean.crm.online;

import java.time.LocalDate;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import pl.nclean.crm.shared.BusinessDates;

@Controller
public class SalesController {
    private final SalesReport sales;
    private final SalesBreakdown breakdown;
    private final PhoneClicks phones;

    public SalesController(SalesReport sales, SalesBreakdown breakdown, PhoneClicks phones) {
        this.sales = sales;
        this.breakdown = breakdown;
        this.phones = phones;
    }

    @GetMapping("/online/results")
    String results(
            @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to, Model model) {
        var today = BusinessDates.today();
        if (to == null) to = today;
        if (from == null) from = to.minusDays(29);
        model.addAttribute("from", from);
        model.addAttribute("to", to);
        model.addAttribute("today", today);
        try {
            var report = sales.results(from, to);
            model.addAttribute("completed", breakdown.completed(from, to));
            model.addAttribute("phones", phones.report(from, to));
            model.addAttribute("total", report.total());
            model.addAttribute("leads", report);
        } catch (IllegalArgumentException ex) {
            model.addAttribute("error", ex.getMessage());
        }
        return "online/results";
    }
}
