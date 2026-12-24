package pl.nclean.crm.security;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import pl.nclean.crm.ui.AccessController;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AccessController.class)
@Import(SecurityConfiguration.class)
@TestPropertySource(properties={"crm.admin.username=test-owner","crm.admin.password-hash=$2b$04$vPFfWN2ts/Qo.OrmFw/A6.kw/qeidSKQtqIHh7.CvomJO.VP1IEIG"})
class OwnerDevicesTest {
    private static final String DEVICE="NCLEAN_CRM_DEVICE";
    @Autowired MockMvc mvc;

    private ResultActions login(String password,boolean keep) throws Exception {
        var request=post("/login").with(csrf()).param("username","test-owner").param("password",password);
        return mvc.perform(keep?request.param("remember-me","on"):request);
    }
    private Cookie remembered() throws Exception {
        return login("haslo-na-probe",true).andExpect(redirectedUrl("/today")).andReturn().getResponse().getCookie(DEVICE);
    }

    @Test void theCookieIsGivenOnlyOnRequestAndOnlyForTheRightPassword() throws Exception {
        login("haslo-na-probe",false).andExpect(redirectedUrl("/today")).andExpect(cookie().doesNotExist(DEVICE));
        login("zle-haslo",true).andExpect(redirectedUrl("/login?error")).andExpect(cookie().maxAge(DEVICE,0));
        login("haslo-na-probe",true).andExpect(cookie().httpOnly(DEVICE,true)).andExpect(cookie().attribute(DEVICE,"SameSite","Strict"))
            .andExpect(cookie().maxAge(DEVICE,30*24*3600)).andExpect(cookie().secure(DEVICE,false));
        mvc.perform(post("/login").secure(true).with(csrf()).param("username","test-owner").param("password","haslo-na-probe").param("remember-me","on"))
            .andExpect(cookie().secure(DEVICE,true));
    }

    /** Behind a proxy in its own container: the CRM sees http although the browser uses https. */
    @Nested @TestPropertySource(properties="server.servlet.session.cookie.secure=true")
    class OnTheServer {
        @Autowired MockMvc server;
        @Test void theCookieNeverTravelsWithoutHttps() throws Exception {
            server.perform(post("/login").with(csrf()).param("username","test-owner").param("password","haslo-na-probe").param("remember-me","on"))
                .andExpect(redirectedUrl("/today")).andExpect(cookie().secure(DEVICE,true));
        }
    }

    @Test void aRememberedDeviceWorksAfterTheSessionEnds() throws Exception {
        var device=remembered();
        mvc.perform(get("/session")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/session").cookie(device)).andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty());
        mvc.perform(get("/login").cookie(device)).andExpect(redirectedUrl("/today"));
        mvc.perform(get("/login")).andExpect(status().isOk());
    }

    @Test void thePublicLoginPageNamesNobody() throws Exception {
        mvc.perform(get("/login").param("error","")).andExpect(content().string(org.hamcrest.Matchers.allOf(
            org.hamcrest.Matchers.containsString("Nieprawidłowe dane logowania."),
            org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("test-owner")),
            org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("PowerShell")))));
    }

    @Test void aChangedCookieIsRefused() throws Exception {
        var device=remembered();
        char last=device.getValue().charAt(20);
        device.setValue(device.getValue().substring(0,20)+(last=='A'?'B':'A')+device.getValue().substring(21));
        mvc.perform(get("/session").cookie(device)).andExpect(status().is3xxRedirection()).andExpect(cookie().maxAge(DEVICE,0));
    }

    @Test void onlyARefusedKeyInvitesTheFormToTryAgain() throws Exception {
        var device=remembered();
        mvc.perform(post("/session").with(csrf()).cookie(device)).andExpect(status().isNoContent());
        mvc.perform(post("/session").with(csrf().useInvalidToken()).cookie(device)).andExpect(status().isForbidden())
            .andExpect(header().string("X-Nclean-Csrf","renew"));
        mvc.perform(post("/session").with(csrf())).andExpect(status().is3xxRedirection());
        mvc.perform(get("/session").with(user("employee").roles("EMPLOYEE"))).andExpect(status().isForbidden())
            .andExpect(header().doesNotExist("X-Nclean-Csrf"));
        mvc.perform(get("/session").cookie(device)).andExpect(status().isOk());
    }

    @Test void loggingOutForgetsThisDevice() throws Exception {
        mvc.perform(post("/logout").with(csrf()).cookie(remembered())).andExpect(redirectedUrl("/login?logout")).andExpect(cookie().maxAge(DEVICE,0));
    }

    @Test void loggingOutEverywhereEndsOtherDevicesAndOpenSessions() throws Exception {
        var lost=remembered();
        var open=(MockHttpSession)mvc.perform(get("/session").cookie(lost)).andExpect(status().isOk()).andReturn().getRequest().getSession(false);
        mvc.perform(get("/session").session(open)).andExpect(status().isOk());
        mvc.perform(post("/settings/devices/logout").with(csrf())).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/session").session(open)).andExpect(status().isOk());

        mvc.perform(post("/settings/devices/logout").with(csrf()).cookie(remembered())).andExpect(redirectedUrl("/login?logout"));
        mvc.perform(get("/session").session(open)).andExpect(status().is3xxRedirection());
        assertThat(open.isInvalid()).isTrue();
        mvc.perform(get("/session").cookie(lost)).andExpect(status().is3xxRedirection()).andExpect(cookie().maxAge(DEVICE,0));
        mvc.perform(get("/session").cookie(remembered())).andExpect(status().isOk());
    }
}
