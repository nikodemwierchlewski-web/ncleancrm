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
import org.springframework.mail.javamail.JavaMailSenderImpl;

class BookingNoticeTest {
    private final JdbcTemplate db=mock(JdbcTemplate.class);
    private final JavaMailSender mail=mock(JavaMailSender.class);

    @Test void briefMailFailureIsRepeatedAndNeverReachesTheCustomer() throws Exception {
        var message=new SimpleMailMessage();
        when(db.query(anyString(),any(RowMapper.class),any(Object[].class))).thenReturn(List.of(message));
        var off=new MailSendException("off");
        doThrow(off,off,off,off).doNothing().when(mail).send(message);
        var notice=notice("wlasciciel@example.invalid");
        notice.pauses=new long[]{0,0};
        notice.received(UUID.randomUUID());
        verify(mail,timeout(5000).times(5)).send(message);
        notice.close();
        assertThat(notice.failing()).isFalse();
        verifyNoMoreInteractions(mail);
    }

    @Test void ownerHearsThatTheMailStopped() throws Exception {
        when(db.query(anyString(),any(RowMapper.class),any(Object[].class))).thenReturn(List.of(new SimpleMailMessage()));
        doThrow(new MailSendException("off")).when(mail).send(any(SimpleMailMessage.class));
        var notice=notice("wlasciciel@example.invalid");
        notice.attempts=1;
        assertThat(notice.failing()).isFalse();
        notice.received(UUID.randomUUID());
        notice.close();
        assertThat(notice.failing()).isTrue();
    }

    @Test void warningEndsWithTheOutageEvenAfterTheAnswer() throws Exception {
        var server=mock(JavaMailSenderImpl.class);
        when(db.query(anyString(),any(RowMapper.class),any(Object[].class))).thenReturn(List.of(new SimpleMailMessage())).thenReturn(List.of());
        doThrow(new MailSendException("off")).when(server).send(any(SimpleMailMessage.class));
        doThrow(new jakarta.mail.MessagingException("off")).doNothing().when(server).testConnection();
        var notice=new BookingNotice(db,server,"wlasciciel@example.invalid","strona@example.invalid","https://example.invalid/crm/online");
        notice.pauses=new long[]{0};
        notice.received(UUID.randomUUID());
        verify(server,timeout(5000).times(2)).testConnection();
        verify(server).send(any(SimpleMailMessage.class));
        for(int i=0;i<100&&notice.failing();i++) Thread.sleep(20);
        assertThat(notice.failing()).isFalse();
        notice.close();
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
