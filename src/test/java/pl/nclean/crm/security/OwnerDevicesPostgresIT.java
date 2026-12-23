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
        new org.testcontainers.containers.PostgreSQLContainer<>("postgres@sha256:31ba9c94a03ada9988f2bb493a22a75eef3a185884533e5cdbcd498ea835b08f");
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
