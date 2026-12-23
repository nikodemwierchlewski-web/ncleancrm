package pl.nclean.crm.fuel;

import java.io.IOException;
import java.util.Map;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/** A photo over the server limit never reaches a controller. The owner's forms read the text, a customer gets a page. */
@RestControllerAdvice
public class UploadErrors {
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<Map<String,String>> tooLarge(HttpServletRequest request,HttpServletResponse response) throws IOException {
        if(request.getRequestURI().endsWith("/rezerwacja")) {
            response.sendError(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
            return null;
        }
        return ResponseEntity.badRequest().body(Map.of("error",ReceiptService.TOO_BIG));
    }
}
