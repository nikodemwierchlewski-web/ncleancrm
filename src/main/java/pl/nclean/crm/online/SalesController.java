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
    public SalesController(SalesReport sales,SalesBreakdown breakdown){this.sales=sales;this.breakdown=breakdown;}
    @GetMapping("/online/results")
    String results(@RequestParam(required=false) LocalDate from,@RequestParam(required=false) LocalDate to,Model model){
        var today=BusinessDates.today();
        if(to==null)to=today;
        if(from==null)from=to.minusDays(29);
        model.addAttribute("from",from);
        model.addAttribute("to",to);
        model.addAttribute("today",today);
        try{
            var rows=sales.results(from,to);
            model.addAttribute("completed",breakdown.completed(from,to));
            model.addAttribute("total",rows.get(0));
            model.addAttribute("services",rows.subList(1,rows.size()));
        }catch(IllegalArgumentException ex){
            model.addAttribute("error",ex.getMessage());
        }
        return "online/results";
    }
}
