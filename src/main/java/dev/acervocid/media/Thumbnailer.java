package dev.acervocid.media;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class Thumbnailer {

    private static final int EDGE = 640;

    public byte[] jpeg(byte[] original, String contentType, String name, String cid) {
        BufferedImage source = read(original, contentType);
        BufferedImage canvas = source == null ? placeholder(name, cid) : fit(source);
        return writeJpeg(canvas);
    }

    private static BufferedImage read(byte[] original, String contentType) {
        if (contentType == null || !contentType.startsWith("image/")) {
            return null;
        }
        if (contentType.contains("svg")) {
            return null;
        }
        try {
            return ImageIO.read(new ByteArrayInputStream(original));
        } catch (IOException failure) {
            return null;
        }
    }

    private static BufferedImage fit(BufferedImage source) {
        double scale = Math.min(1d, Math.min(EDGE / (double) source.getWidth(), EDGE / (double) source.getHeight()));
        int width = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(source.getHeight() * scale));
        BufferedImage canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D pen = canvas.createGraphics();
        pen.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        pen.setColor(new Color(0xF3, 0xEC, 0xDF));
        pen.fillRect(0, 0, width, height);
        pen.drawImage(source, 0, 0, width, height, null);
        pen.dispose();
        return canvas;
    }

    private static BufferedImage placeholder(String name, String cid) {
        BufferedImage canvas = new BufferedImage(EDGE, EDGE, BufferedImage.TYPE_INT_RGB);
        Graphics2D pen = canvas.createGraphics();
        pen.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        pen.setColor(new Color(0xE7, 0xDC, 0xC8));
        pen.fillRect(0, 0, EDGE, EDGE);
        pen.setColor(new Color(0x6E, 0x1F, 0x1F));
        pen.drawOval(48, 48, EDGE - 96, EDGE - 96);
        pen.drawOval(70, 70, EDGE - 140, EDGE - 140);
        pen.setFont(new Font(Font.SERIF, Font.PLAIN, 42));
        String label = name == null || name.isBlank() ? "arquivo" : name;
        if (label.length() > 28) {
            label = label.substring(0, 28);
        }
        pen.drawString(label, 90, EDGE / 2);
        pen.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 22));
        pen.setColor(new Color(0x24, 0x19, 0x10));
        String stamp = cid.length() > 18 ? cid.substring(0, 18) : cid;
        pen.drawString(stamp, 90, EDGE / 2 + 48);
        pen.dispose();
        return canvas;
    }

    private static byte[] writeJpeg(BufferedImage image) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
            try (ImageOutputStream output = ImageIO.createImageOutputStream(bytes)) {
                writer.setOutput(output);
                ImageWriteParam param = writer.getDefaultWriteParam();
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(0.82f);
                writer.write(null, new IIOImage(image, null, null), param);
            } finally {
                writer.dispose();
            }
            return bytes.toByteArray();
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
