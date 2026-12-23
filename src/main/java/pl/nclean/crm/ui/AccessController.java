package pl.nclean.crm.ui;
import java.security.Principal;
import java.util.Map;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.http.*;
import pl.nclean.crm.security.OwnerDevices;
@Controller
public class AccessController {
 private final OwnerDevices devices;
 public AccessController(OwnerDevices devices){this.devices=devices;}
    @GetMapping("/offline.html") String offline(){return "access/offline";}
 /** A remembered device may land here after its session ended; it needs no password. */
 @GetMapping("/login") public String login(Principal owner){return owner==null?"access/login":"redirect:/today";}
 @PostMapping("/settings/devices/logout") public String logOutEverywhere(){devices.logOutEverywhere();return "redirect:/login?logout";}
 @GetMapping("/logout") public String logout(){return "access/logout";}
 /** Accepted only with a key which fits the current session; forms sent by the browser ask here first. */
 @PostMapping("/session") public ResponseEntity<Void> sessionKey(){return ResponseEntity.noContent().build();}
 @GetMapping("/session") @ResponseBody public ResponseEntity<Map<String,String>> session(CsrfToken csrf){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("parameter",csrf.getParameterName(),"token",csrf.getToken()));}
}
