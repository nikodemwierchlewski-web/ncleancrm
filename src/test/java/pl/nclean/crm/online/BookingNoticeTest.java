package pl.nclean.crm.online;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

class BookingNoticeTest {
    private final JdbcTemplate db=mock(JdbcTemplate.class);
    private final JavaMailSender mail=mock(JavaMailSender.class);

    @Test void briefMailFailureIsRepeatedAndNeverReachesTheCustomer() throws Exception {
        var message=new SimpleMailMessage();
        when(db.query(anyString(),any(RowMapper.class),any(Object[].class))).thenReturn(List.of(message));
        doThrow(new MailSendException("off")).doThrow(new MailSendException("off")).doNothing().when(mail).send(message);
        var notice=notice("wlasciciel@example.invalid");
        notice.pauses=new long[]{0,0,0};
        notice.received(UUID.randomUUID());
        verify(mail,timeout(5000).times(3)).send(message);
        notice.close();
        assertThat(notice.failing()).isFalse();
        verifyNoMoreInteractions(mail);
    }

    @Test void ownerHearsThatTheMailStopped() throws Exception {
        when(db.query(anyString(),any(RowMapper.class),any(Object[].class))).thenReturn(List.of(new SimpleMailMessage()));
        doThrow(new MailSendException("off")).when(mail).send(any(SimpleMailMessage.class));
        var notice=notice("wlasciciel@example.invalid");
        notice.pauses=new long[0];
        assertThat(notice.failing()).isFalse();
        notice.received(UUID.randomUUID());
        notice.close();
        assertThat(notice.failing()).isTrue();
    }

    @Test void nothingGoesOutAfterTheAnswerOrWithoutAnAddress() throws Exception {
        when(db.query(anyString(),any(RowMapper.class),any(Object[].class))).thenReturn(List.of());
        for(String owner:List.of("wlasciciel@example.invalid"," ")) {
            var notice=notice(owner);
            notice.received(UUID.randomUUID());
            notice.close();
        }
        verifyNoInteractions(mail);
        assertThat(mockingDetails(db).getInvocations()).hasSize(1);
    }

    private BookingNotice notice(String owner) {
        return new BookingNotice(db,mail,owner,"strona@example.invalid","https://example.invalid/crm/online");
    }
}
