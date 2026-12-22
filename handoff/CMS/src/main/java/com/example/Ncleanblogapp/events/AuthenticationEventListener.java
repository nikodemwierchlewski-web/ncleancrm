package com.example.Ncleanblogapp.events;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AbstractAuthenticationFailureEvent;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;
import org.springframework.stereotype.Component;

import com.example.Ncleanblogapp.models.FishWebEmail;
import com.example.Ncleanblogapp.services.LoginAttemptService;
import com.example.Ncleanblogapp.services.NcleanEmailService;

import jakarta.servlet.http.HttpServletRequest;

@Component
public class AuthenticationEventListener {
    
    @Autowired
    private HttpServletRequest request;

    @Autowired
    private LoginAttemptService loginFailure;
    
    @Autowired
    private NcleanEmailService emailService;

    @EventListener
    public void onFailureLoginEventListener(AbstractAuthenticationFailureEvent event){
        final String xfHeader = request.getHeader("X-Forwarded-For");
                if(loginFailure.isBlocked()){
            FishWebEmail warningEmail = new FishWebEmail();
            warningEmail.setIp(request.getRemoteAddr());
            warningEmail.setAccessNumbers(loginFailure.MAX_ATTEMPT);
            emailService.sendWarningMessage(warningEmail);
        } else {
        
        if(xfHeader == null || xfHeader.isEmpty() || !xfHeader.contains(request.getRemoteAddr())){
            loginFailure.loginFailed(request.getRemoteAddr());
        } else {
            loginFailure.loginFailed(xfHeader.split(",")[0]);
        }
    }
    }


    @EventListener
    public void onAuthenticationFailure(SimpleUrlAuthenticationFailureHandler event){
        if(loginFailure.isBlocked()){
            FishWebEmail warningEmail = new FishWebEmail();
            warningEmail.setIp(request.getRemoteAddr());
            warningEmail.setAccessNumbers(loginFailure.MAX_ATTEMPT);
            emailService.sendWarningMessage(warningEmail);
        } else {
        }
    }
}
