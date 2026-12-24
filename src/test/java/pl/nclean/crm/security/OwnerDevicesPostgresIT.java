package pl.nclean.crm.security;

import jakarta.servlet.http.Cookie;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import static org.assertj.core.api.Assertions.assertThat;

@org.testcontainers.junit.jupiter.Testcontainers
class OwnerDevicesPostgresIT {
    @org.testcontainers.junit.jupiter.Container static final org.testcontainers.containers.PostgreSQLContainer<?> PG=
        new org.testcontainers.containers.PostgreSQLContainer<>("postgres@sha256:00bac32e99d4924150fa2a55aa5ae7ef0cea493b04f9484af55219ca20152a57");
    private final InMemoryUserDetailsManager users=new InMemoryUserDetailsManager(User.withUsername("owner").password("hash").roles("OWNER").build());

    private Authentication open(OwnerDevices devices,Cookie device){
        var request=new MockHttpServletRequest();request.setCookies(device);
        return devices.autoLogin(request,new MockHttpServletResponse());
    }

    @Test void rememberedLoginSurvivesARestartUntilEveryDeviceIsLoggedOut() {
        var database=new DriverManagerDataSource(PG.getJdbcUrl(),PG.getUsername(),PG.getPassword());
        Flyway.configure().dataSource(database).load().migrate();
        var db=new JdbcTemplate(database);
        var request=new MockHttpServletRequest();request.setParameter("remember-me","on");
        var response=new MockHttpServletResponse();
        new OwnerDevices(users,db).loginSuccess(request,response,
            UsernamePasswordAuthenticationToken.authenticated(users.loadUserByUsername("owner"),null,java.util.List.of()));
        var device=response.getCookie(OwnerDevices.COOKIE);

        var restarted=new OwnerDevices(users,db);
        assertThat(open(restarted,device).getAuthorities()).extracting(Object::toString).containsExactly("ROLE_OWNER");
        restarted.logOutEverywhere();
        assertThat(open(restarted,device)).isNull();
        assertThat(open(new OwnerDevices(users,db),device)).isNull();
    }
}
