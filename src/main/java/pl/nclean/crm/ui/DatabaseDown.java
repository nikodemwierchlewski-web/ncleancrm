package pl.nclean.crm.ui;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import java.sql.SQLTransientConnectionException;
import java.util.Map;
import org.springframework.boot.autoconfigure.web.WebProperties;
import org.springframework.boot.webmvc.autoconfigure.error.DefaultErrorViewResolver;
import org.springframework.context.ApplicationContext;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.ModelAndView;

/** Without the database the owner reads what to do, instead of „program error”. Every other error keeps its usual screen. */
@Component
class DatabaseDown extends DefaultErrorViewResolver {
    DatabaseDown(ApplicationContext context, WebProperties web) { super(context, web.getResources()); }

    @Override
    public ModelAndView resolveErrorView(HttpServletRequest request, HttpStatus status, Map<String, Object> model) {
        var cause = (Throwable) request.getAttribute(RequestDispatcher.ERROR_EXCEPTION);
        for (int depth = 0; cause != null && depth < 20; depth++, cause = cause.getCause())
            if (cause instanceof SQLTransientConnectionException || cause instanceof DataAccessResourceFailureException)
                return new ModelAndView("error/503", model, HttpStatus.SERVICE_UNAVAILABLE);
        return super.resolveErrorView(request, status, model);
    }
}
