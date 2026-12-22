package pl.nclean.crm.security;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

// Covered by the default OWNER rule. No identity data or session material in the response.
@RestController
@ConditionalOnProperty(name = "crm.cms.enabled", havingValue = "true")
public class CmsSessionController {
    @GetMapping("/internal/cms-session")
    ResponseEntity<Void> check() {
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore())
                .header("X-Nclean-Session", "owner").build();
    }
}
