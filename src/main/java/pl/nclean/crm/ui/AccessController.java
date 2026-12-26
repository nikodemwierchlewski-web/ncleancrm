package pl.nclean.crm.ui;

import java.security.Principal;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import pl.nclean.crm.security.OwnerDevices;

@Controller
public class AccessController {
    private final OwnerDevices devices;
    /** Only on the owner's own computer: nobody else can open that page, so the login name may fill itself in. */
    private final String computerLogin;

    public AccessController(
            OwnerDevices devices,
            @Value("${crm.backup.directory:}") String copies,
            @Value("${crm.admin.username}") String login) {
        this.devices = devices;
        computerLogin = copies.isBlank() ? null : login;
    }

    @GetMapping("/offline.html")
    String offline() {
        return "access/offline";
    }
    /** A remembered device may land here after its session ended; it needs no password. */
    @GetMapping("/login")
    public String login(Principal owner, Model model) {
        if (owner != null) return "redirect:/today";
        model.addAttribute("computerLogin", computerLogin);
        return "access/login";
    }

    @PostMapping("/settings/devices/logout")
    public String logOutEverywhere() {
        devices.logOutEverywhere();
        return "redirect:/login?logout";
    }

    @GetMapping("/logout")
    public String logout() {
        return "access/logout";
    }
    /** Accepted only with a key which fits the current session; forms sent by the browser ask here first. */
    @PostMapping("/session")
    public ResponseEntity<Void> sessionKey() {
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/session")
    @ResponseBody
    public ResponseEntity<Map<String, String>> session(CsrfToken csrf) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(Map.of("parameter", csrf.getParameterName(), "token", csrf.getToken()));
    }
}
