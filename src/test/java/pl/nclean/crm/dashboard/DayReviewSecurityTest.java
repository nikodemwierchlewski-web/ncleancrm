package pl.nclean.crm.dashboard;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import pl.nclean.crm.work.*;
import pl.nclean.crm.security.SecurityConfiguration;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@WebMvcTest(DayReviewController.class)
@Import(SecurityConfiguration.class)
@TestPropertySource(properties={"crm.admin.username=test-owner","crm.admin.password-hash=$2a$12$....................................................."})
class DayReviewSecurityTest {
 @Autowired MockMvc mvc;@MockitoBean DayReviewService review;@MockitoBean WorkService work;
 @MockitoBean pl.nclean.crm.records.CompletionDefaults defaults;@MockitoBean pl.nclean.crm.records.CrmRecords records;@MockitoBean pl.nclean.crm.context.ContextService context;@MockitoBean DashboardService dashboard;
 @Test void newContextAndImagesRequireOwnerAndCsrf() throws Exception {
  for(String p:new String[]{"/day-closeout"}){mvc.perform(get(p)).andExpect(status().is3xxRedirection());mvc.perform(get(p).with(user("employee").roles("EMPLOYEE"))).andExpect(status().isForbidden());}
  for(String p:new String[]{"/day-closeout/1","/day-closeout/close"}){mvc.perform(post(p).with(user("owner").roles("OWNER"))).andExpect(status().isForbidden());mvc.perform(post(p).with(user("employee").roles("EMPLOYEE")).with(csrf())).andExpect(status().isForbidden());}
 }
 @Test void dayOutsideTheCalendarIsRefusedWithoutAServerError() throws Exception {
  for(String day:new String[]{"1999-12-31","2101-01-01","+999999-01-01","jutro"})
   mvc.perform(get("/day-closeout").param("date",day).with(user("owner").roles("OWNER"))).andExpect(status().isBadRequest());
  mvc.perform(post("/day-closeout/1").param("date","2026-06-01").param("return_to","order").with(user("owner").roles("OWNER")).with(csrf())).andExpect(status().isOk());
  org.mockito.Mockito.doThrow(org.junit.jupiter.api.Assertions.assertThrows(NumberFormatException.class,()->Long.parseLong("abc"))).when(review).save(org.mockito.ArgumentMatchers.anyLong(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.anyMap(),org.mockito.ArgumentMatchers.any());
  mvc.perform(post("/day-closeout/1").param("date","2026-06-01").param("return_to","order").with(user("owner").roles("OWNER")).with(csrf()))
     .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Sprawdź liczby w formularzu."));
 }
}
