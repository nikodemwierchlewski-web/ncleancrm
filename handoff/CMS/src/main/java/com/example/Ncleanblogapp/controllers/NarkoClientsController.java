package com.example.Ncleanblogapp.controllers;

import java.util.List;

import org.jsoup.Jsoup;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.Ncleanblogapp.models.NewsletterBody;
import com.example.Ncleanblogapp.models.Subscriber;
import com.example.Ncleanblogapp.services.EmailNarcoClientsService;
import com.example.Ncleanblogapp.services.FormRejected;
import com.example.Ncleanblogapp.services.MultiMailingService;
import com.example.Ncleanblogapp.services.NewsletterBodyService;

import lombok.RequiredArgsConstructor;

/** Zakładka „Newsletter”: osoby zapisane na polonarko.com, wiadomość powitalna i wysyłka do wszystkich. */
@Controller
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
public class NarkoClientsController {
    private static final int ON_PAGE = 50;

    private final EmailNarcoClientsService clients;
    private final NewsletterBodyService welcome;
    private final MultiMailingService mailing;

    @GetMapping("/manage/narco-clients")
    public String list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "1") int page, Model model) {
        List<Subscriber> all = clients.subscribers(), found = EmailNarcoClientsService.matching(all, q);
        int pages = Math.max(1, (found.size() + ON_PAGE - 1) / ON_PAGE), now = Math.min(Math.max(page, 1), pages);
        model.addAttribute("all", all.size()).addAttribute("total", people(all.size())).addAttribute("q", q.strip())
            .addAttribute("people", found.subList((now - 1) * ON_PAGE, Math.min(now * ON_PAGE, found.size())))
            .addAttribute("page", now).addAttribute("pages", pages);
        return "newsletter";
    }

    /** Po usunięciu wracamy w to samo miejsce listy, bo niechciane zapisy kasuje się po kolei. */
    @PostMapping("/narko-clients/delete/{clientId}")
    public String deleteNarkoClient(@PathVariable("clientId") Long id, @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "1") int page, RedirectAttributes redirect) {
        clients.deleteEmailClient(id);
        redirect.addFlashAttribute("success", "Usunięte z newslettera.");
        if (!q.isBlank()) redirect.addAttribute("q", q);
        if (page > 1) redirect.addAttribute("page", page);
        return "redirect:/manage/narco-clients";
    }

    // Numer wiadomości wybiera serwer, a nie formularz.
    @InitBinder("message")
    void onlyFormFields(WebDataBinder binder) {
        binder.setAllowedFields("title", "body");
    }

    @GetMapping("/narko-newsletter")
    public String welcome(Model model) {
        return welcomeForm(model, welcome.current().orElseGet(NewsletterBody::new), null);
    }

    @PostMapping("/narko-newsletter")
    public String saveWelcome(@ModelAttribute("message") NewsletterBody message, Model model, RedirectAttributes redirect) {
        try {
            check(message);
            welcome.save(message.getTitle().strip(), message.getBody());
            redirect.addFlashAttribute("success", "Zapisane.");
            return "redirect:/narko-newsletter";
        } catch (FormRejected rejected) {
            return welcomeForm(model, message, rejected.getMessage());
        }
    }

    @GetMapping("/narko-mailing")
    public String mailing(Model model) {
        return mailingForm(model, new NewsletterBody(), null);
    }

    @PostMapping("/narko-mailing")
    public String send(@ModelAttribute("message") NewsletterBody message, Model model, RedirectAttributes redirect) {
        try {
            check(message);
            var sent = mailing.executeMail(message);
            if (sent.all() == 0) throw new FormRejected("Na liście nie ma jeszcze nikogo, do kogo można wysłać.");
            if (sent.now() == 0) throw new FormRejected("Nie udało się wysłać, nikt nie dostał wiadomości. Spróbuj za chwilę. Tekst został na tej stronie.");
            redirect.addFlashAttribute("success", sent.now() == sent.all() ? "Wysłane do " + receivers(sent.all()) + "."
                : sent.more() ? "Wysyłka trwa. Wiadomość dostanie " + people(sent.all()) + "."
                : "Wysłane do " + sent.now() + " z " + receivers(sent.all()) + ". Pozostałe adresy odrzuciła poczta.");
            return "redirect:/manage/narco-clients";
        } catch (FormRejected rejected) {
            return mailingForm(model, message, rejected.getMessage());
        }
    }

    // Dawny ekran z dwoma przyciskami pobierania.
    @GetMapping("/profile/manage")
    public String oldDownloads() {
        return "redirect:/manage/narco-clients";
    }

    private static String welcomeForm(Model model, NewsletterBody message, String error) {
        model.addAttribute("message", message).addAttribute("error", error);
        return "newsletter_form";
    }

    private String mailingForm(Model model, NewsletterBody message, String error) {
        int count = mailing.recipients().size();
        model.addAttribute("message", message).addAttribute("error", error).addAttribute("count", count)
            .addAttribute("receivers", receivers(count));
        return "newsletter_form";
    }

    private static void check(NewsletterBody message) {
        if (message.getTitle() == null || message.getTitle().isBlank()) throw new FormRejected("Wpisz tytuł wiadomości.");
        var body = Jsoup.parse(message.getBody() == null ? "" : message.getBody());
        if (body.text().isBlank() && body.select("img").isEmpty()) throw new FormRejected("Wpisz treść wiadomości.");
    }

    /** „1 osoba”, „3 osoby”, „12 osób”. */
    static String people(int count) {
        int last = count % 10, two = count % 100;
        return count + (count == 1 ? " osoba" : last >= 2 && last <= 4 && (two < 12 || two > 14) ? " osoby" : " osób");
    }

    /** „do 1 osoby”, „do 12 osób”. */
    static String receivers(int count) {
        return count + (count == 1 ? " osoby" : " osób");
    }
}
