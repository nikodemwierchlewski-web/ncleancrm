package pl.nclean.crm.fuel;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Collections;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class PhotoQueueTest {
    /** Several customers can send a photo in the same second. Nobody is told to try again. */
    @Test void photosSentAtTheSameMomentAreAllAccepted() throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2400, 1800, BufferedImage.TYPE_INT_RGB), "jpeg", out);
        var photo = new MockMultipartFile("photo", "sofa.jpg", "image/jpeg", out.toByteArray());
        var service = new ReceiptService(null);
        var start = new CyclicBarrier(6);
        Callable<byte[]> send = () -> { start.await(); return service.normalize(photo); };
        var people = Executors.newFixedThreadPool(6);
        try {
            for (var answer : people.invokeAll(Collections.nCopies(6, send))) assertThat(answer.get()).isNotEmpty();
        } finally {
            people.shutdown();
        }
    }
}
