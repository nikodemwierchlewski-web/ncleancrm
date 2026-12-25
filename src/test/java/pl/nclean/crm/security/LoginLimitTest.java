package pl.nclean.crm.security;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import static org.assertj.core.api.Assertions.assertThat;

class LoginLimitTest {
    private final AtomicLong now = new AtomicLong(1_000);
    private final LoginLimit limit = new LoginLimit(now::get);

    private String answer(String method, String path, String address) throws Exception {
        var request = new MockHttpServletRequest(method, "/crm" + path);
        request.setContextPath("/crm");
        request.setRemoteAddr(address);
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();
        limit.doFilter(request, response, chain);
        return chain.getRequest() == null ? response.getRedirectedUrl() : "passed";
    }

    @Test void tenWrongPasswordsStopOnlyThatAddressForAQuarter() throws Exception {
        for (int i = 0; i < LoginLimit.ATTEMPTS; i++) {
            assertThat(answer("POST", "/login", "192.0.2.1")).isEqualTo("passed");
            limit.failed("192.0.2.1");
        }
        assertThat(answer("POST", "/login", "192.0.2.1")).isEqualTo("/crm/login?wait");
        assertThat(answer("GET", "/login", "192.0.2.1")).isEqualTo("passed");
        assertThat(answer("POST", "/rezerwacja", "192.0.2.1")).isEqualTo("passed");
        assertThat(answer("POST", "/login", "192.0.2.2")).isEqualTo("passed");
        now.addAndGet(LoginLimit.PAUSE);
        assertThat(answer("POST", "/login", "192.0.2.1")).isEqualTo("passed");
        limit.failed("192.0.2.1");
        assertThat(limit.stopped("192.0.2.1")).isFalse();
    }

    @Test void visitorsBehindTheProxyAreCountedSeparatelyAndNobodyFromOutsideCanPretend() {
        var request = new MockHttpServletRequest();
        request.setRemoteAddr("172.18.0.4");
        assertThat(LoginLimit.visitor(request)).isEqualTo("172.18.0.4");
        request.addHeader("X-Forwarded-For", "192.0.2.77, 203.0.113.5");
        assertThat(LoginLimit.visitor(request)).isEqualTo("203.0.113.5");
        request.setRemoteAddr("198.51.100.3");
        assertThat(LoginLimit.visitor(request)).isEqualTo("198.51.100.3");
    }

    @Test void correctPasswordClearsEarlierMistakesAndManyAddressesDoNotFillTheMemory() {
        for (int i = 1; i < LoginLimit.ATTEMPTS; i++) limit.failed("192.0.2.1");
        limit.succeeded("192.0.2.1");
        limit.failed("192.0.2.1");
        assertThat(limit.stopped("192.0.2.1")).isFalse();
        for (int i = 0; i < 20_000; i++) limit.failed("2001:db8::" + Integer.toHexString(i));
        for (int i = 0; i < LoginLimit.ATTEMPTS; i++) limit.failed("192.0.2.9");
        assertThat(limit.stopped("192.0.2.9")).isTrue();
    }
}
