package zvezdo4et.anyconvert.strategy;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

public class ImageConversionStrategy implements ConversionStrategy {
    @Override
    public void convert(File source, File destination, String format) throws IOException {
        BufferedImage image = ImageIO.read(source);
        if (image == null) {
            throw new IOException("Unsupported image format or corrupted file");
        }
        if (format.equalsIgnoreCase("jpg") || format.equalsIgnoreCase("jpeg") || format.equalsIgnoreCase("bmp")) {
            BufferedImage rgbImage = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
            rgbImage.createGraphics().drawImage(image, 0, 0, null);
            image = rgbImage;
        }
        boolean success = ImageIO.write(image, format, destination);
        if (!success) {
            throw new IOException("Writer not found for format: " + format);
        }
    }
}