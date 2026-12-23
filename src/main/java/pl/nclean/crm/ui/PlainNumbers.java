package pl.nclean.crm.ui;

import java.beans.PropertyEditorSupport;
import java.math.BigDecimal;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.InitBinder;
import pl.nclean.crm.shared.DecimalInput;

/** Decimal request parameters follow the same rules as DecimalInput. */
@ControllerAdvice
class PlainNumbers {
    @InitBinder
    void decimals(WebDataBinder binder) {
        binder.registerCustomEditor(BigDecimal.class, new PropertyEditorSupport() {
            @Override public void setAsText(String text) {
                setValue(text == null || text.isBlank() ? null : DecimalInput.number(text));
            }
        });
    }
}
