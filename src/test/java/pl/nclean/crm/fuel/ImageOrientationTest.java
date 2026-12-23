package pl.nclean.crm.fuel;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import java.awt.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.*;
import static org.junit.jupiter.api.Assertions.*;
class ImageOrientationTest {
    @Test void boundedDecodeAndRecoveryAfterInvalidUpload() throws Exception {
        var service=new ReceiptService(null);
        for(int i=0;i<4;i++) assertThrows(IllegalArgumentException.class, ()->service.normalize(null));
        var image=new BufferedImage(6000,600,BufferedImage.TYPE_INT_RGB);
        var encoded=new ByteArrayOutputStream();
        ImageIO.write(image,"png",encoded);
        var result=ImageIO.read(new ByteArrayInputStream(service.normalize(
            new MockMultipartFile("photo","wide.png","image/png",encoded.toByteArray()))));
        assertEquals(3000,result.getWidth());
        assertEquals(300,result.getHeight());
    }
    @Test void rotatesRealJpegPixelsAndRemovesExif() throws Exception {
        var image=new BufferedImage(120,60,BufferedImage.TYPE_INT_RGB);var g=image.createGraphics();g.setColor(Color.RED);g.fillRect(0,0,60,60);g.setColor(Color.BLUE);g.fillRect(60,0,60,60);g.dispose();
        var encoded=new ByteArrayOutputStream();ImageIO.write(image,"jpeg",encoded);byte[] jpeg=encoded.toByteArray();
        for(int orientation=1;orientation<=8;orientation++){
            byte[] metadata={(byte)255,(byte)225,0,34,'E','x','i','f',0,0,'I','I',42,0,8,0,0,0,1,0,18,1,3,0,1,0,0,0,(byte)orientation,0,0,0,0,0,0,0};
            var full=new ByteArrayOutputStream();full.write(jpeg,0,2);full.write(metadata);full.write(jpeg,2,jpeg.length-2);byte[] original=full.toByteArray();assertEquals(orientation,ImageOrientation.read(original));
            byte[] normalized=new ReceiptService(null).normalize(new MockMultipartFile("image","phone.jpg","image/jpeg",original));var result=ImageIO.read(new ByteArrayInputStream(normalized));
            assertEquals(orientation>=5?60:120,result.getWidth());assertEquals(orientation>=5?120:60,result.getHeight());assertEquals(1,ImageOrientation.read(normalized));
            boolean topLeftRed=switch(orientation){case 1,4,5,6->true;default->false;};var sample=new Color(result.getRGB(10,10));assertTrue(topLeftRed?sample.getRed()>sample.getBlue():sample.getBlue()>sample.getRed());
        }
    }
    @Test void photoFromANewPhoneIsAcceptedAndMadeSmaller() throws Exception {
        // Complete synthetic 6000x4000 PNG, generated from a solid color, no customer data.
        byte[] bytes;try(var stream=getClass().getResourceAsStream("/images/24mp-synthetic.png")){bytes=stream.readAllBytes();}
        var result=ImageIO.read(new ByteArrayInputStream(new ReceiptService(null).normalize(new MockMultipartFile("image","24mp.png","image/png",bytes))));
        assertEquals(3000,result.getWidth());assertEquals(2000,result.getHeight());
    }
    @Test void rejectsDecodedResolutionBeforeAllocatingPixels() throws Exception {
        var encoded=new ByteArrayOutputStream();ImageIO.write(new BufferedImage(8,8,BufferedImage.TYPE_INT_RGB),"png",encoded);
        var png=java.nio.ByteBuffer.wrap(encoded.toByteArray());
        // Only the header claims 100 megapixels; its checksum is corrected so that nothing but the size can refuse it.
        png.putInt(16,20000).putInt(20,5000);var sum=new java.util.zip.CRC32();sum.update(png.array(),12,17);png.putInt(29,(int)sum.getValue());
        assertTooBig(new MockMultipartFile("image","100mp.png","image/png",png.array()));
    }
    @Test void progressiveJpegNeedsMoreMemorySoItsLimitIsLower() throws Exception {
        byte[] small=jpeg(true);
        assertTrue(ImageOrientation.progressive(small));assertFalse(ImageOrientation.progressive(jpeg(false)));
        assertFalse(ImageOrientation.progressive(new byte[]{(byte)255,(byte)216,(byte)255,(byte)192}));
        assertEquals(120,ImageIO.read(new ByteArrayInputStream(new ReceiptService(null).normalize(new MockMultipartFile("image","small.jpg","image/jpeg",small)))).getWidth());
        int frame=0;while((small[frame]&255)!=255||(small[frame+1]&255)!=0xC2)frame++;
        java.nio.ByteBuffer.wrap(small).putShort(frame+5,(short)4000).putShort(frame+7,(short)6000);
        assertTooBig(new MockMultipartFile("image","progressive-24mp.jpg","image/jpeg",small));
    }
    private static byte[] jpeg(boolean progressive) throws Exception {
        var writer=ImageIO.getImageWritersByFormatName("jpeg").next();var options=writer.getDefaultWriteParam();
        options.setProgressiveMode(progressive?javax.imageio.ImageWriteParam.MODE_DEFAULT:javax.imageio.ImageWriteParam.MODE_DISABLED);
        var bytes=new ByteArrayOutputStream();
        try(var out=ImageIO.createImageOutputStream(bytes)){writer.setOutput(out);writer.write(null,new javax.imageio.IIOImage(new BufferedImage(120,60,BufferedImage.TYPE_INT_RGB),null,null),options);}
        finally{writer.dispose();}
        return bytes.toByteArray();
    }
    private static void assertTooBig(MockMultipartFile file){
        assertEquals(ReceiptService.TOO_BIG,assertThrows(IllegalArgumentException.class,()->new ReceiptService(null).normalize(file)).getMessage());
    }
    @Test void malformedOffsetsAndHeicAreSafe() {
        assertEquals(1,ImageOrientation.read(new byte[]{(byte)255,(byte)216,(byte)255,(byte)225,127,127}));
        var invalid=new MockMultipartFile("image","photo.heic","image/heic",new byte[]{0,0,0,24,'f','t','y','p','h','e','i','c'});
        assertTrue(assertThrows(IllegalArgumentException.class,()->new ReceiptService(null).normalize(invalid)).getMessage().contains("HEIC"));
    }
}
