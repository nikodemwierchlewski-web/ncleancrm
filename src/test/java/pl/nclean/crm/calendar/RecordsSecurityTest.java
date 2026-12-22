package pl.nclean.crm.calendar;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import pl.nclean.crm.records.*;
import pl.nclean.crm.security.SecurityConfiguration;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@WebMvcTest(controllers=RecordsController.class, properties="crm.cms.enabled=true")
@Import({SecurityConfiguration.class, pl.nclean.crm.security.CmsSessionController.class})
@TestPropertySource(properties={"crm.admin.username=test-owner","crm.admin.password-hash=$2a$12$....................................................."})
class RecordsSecurityTest {
 @Autowired MockMvc mvc;
 @Test void onlyOwnerMayConfirmCmsSession() throws Exception {
  String url="/internal/cms-session";
  mvc.perform(get(url)).andExpect(status().is3xxRedirection()).andExpect(header().doesNotExist("X-Nclean-Session"));
  mvc.perform(get(url).with(user("employee").roles("EMPLOYEE"))).andExpect(status().isForbidden());
  mvc.perform(get(url).with(user("owner").roles("OWNER"))).andExpect(status().isNoContent())
    .andExpect(header().string("X-Nclean-Session","owner")).andExpect(header().string("Cache-Control","no-store"));
  mvc.perform(get("/crm/more").contextPath("/crm").with(user("owner").roles("OWNER")))
    .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/panel-blog\"")));
 }
 @MockitoBean CrmRecords data;
 @MockitoBean ChemistryService chemistry;
 @MockitoBean ActualUsageService actualUsage;
 @MockitoBean LastVisitNotes lastVisitNotes;
 @Test void ownerSeesTheSameNavigationAndBothSettingsSections() throws Exception {
  mvc.perform(get("/settings").with(user("owner").roles("OWNER"))).andExpect(status().isOk()).andExpect(view().name("settings/index"))
    .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/settings/services\"")))
    .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/settings/areas\"")))
    .andExpect(content().string(org.hamcrest.Matchers.containsString("Główna nawigacja")));
 }
 @Test void recordsRequireOwnerAndCsrf() throws Exception {
  for(String path:new String[]{"/more","/customers","/settings","/settings/services","/orders","/orders/day?day=2026-01-01"}){
   mvc.perform(get(path)).andExpect(status().is3xxRedirection());
   mvc.perform(get(path).with(user("employee").roles("EMPLOYEE"))).andExpect(status().isForbidden());
  }
  for(String path:new String[]{"/customers","/customers/search","/customers/lookup","/customers/same-phone","/settings/services","/settings/services/category","/orders","/orders/1","/settings/services/chemicals","/settings/services/1/chemistry","/orders/1/items/0/actual","/settings/services/1/suggestion"}){
   mvc.perform(post(path).with(user("owner").roles("OWNER"))).andExpect(status().isForbidden());
   mvc.perform(post(path).with(user("employee").roles("EMPLOYEE")).with(csrf())).andExpect(status().isForbidden());
  }
 }
}
