package pl.nclean.crm.privacy;

import java.security.Principal;
import java.util.TreeSet;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pl.nclean.crm.backup.BackupStatus;

@Controller
public class PrivacyController {
    private final DataErasure data;
    private final BackupStatus backup;
    public PrivacyController(DataErasure data,BackupStatus backup){this.data=data;this.backup=backup;}

    @GetMapping("/settings/data")
    String page(@RequestParam(defaultValue="12") int months,Model m){
        m.addAttribute("old",data.old(DataErasure.MONTHS.contains(months)?months:12));
        m.addAttribute("periods",new TreeSet<>(DataErasure.MONTHS));
        m.addAttribute("history",data.history());
        m.addAttribute("backup",backup.current());
        return "privacy/data";
    }

    @PostMapping("/settings/data/old")
    String old(@RequestParam int months,@RequestParam int expected,@RequestParam(defaultValue="false") boolean confirmed,
               Principal actor,RedirectAttributes flash){
        try{
            if(!confirmed) throw new IllegalArgumentException("Zaznacz potwierdzenie.");
            flash.addFlashAttribute("erased",data.eraseOld(months,expected,actor.getName()));
        }catch(IllegalArgumentException ex){flash.addFlashAttribute("error",ex.getMessage());}
        return "redirect:/settings/data?months="+months;
    }

    @PostMapping("/customers/{id}/erase")
    String customer(@PathVariable long id,@RequestParam long version,@RequestParam(defaultValue="false") boolean confirmed,
                    Principal actor,RedirectAttributes flash){
        try{
            if(!confirmed) throw new IllegalArgumentException("Zaznacz potwierdzenie.");
            data.eraseCustomer(id,version,actor.getName());
        }catch(IllegalArgumentException ex){
            flash.addFlashAttribute("eraseError",ex.getMessage());
            return "redirect:/customers/"+id+"#erase";
        }
        return "redirect:/customers/"+id;
    }
}
