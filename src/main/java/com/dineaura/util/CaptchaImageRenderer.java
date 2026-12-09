package com.dineaura.util;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * Ve anh captcha PNG. Chu duoc ve tu bang ma tran diem 5x7 co san trong code (KHONG dung font he thong), nen chay
 * duoc ca tren may chu / container khong cai font hay fontconfig - java.awt.Font o do hay ngat loi luc chay.
 * Moi ky tu bi xoay, dich len xuong va uon song, phu them duong nhieu va cham nhieu de kho doc bang may.
 */
public final class CaptchaImageRenderer {
    /** Bo ky tu dung de sinh captcha: bo cac ky tu de nham (0/O, 1/I/L, 8/B, 5/S, 2/Z, U/V, G/6, Q/O). */
    public static final String ALPHABET = "2345679ACDEFHJKLMNPRTUWXY";

    public static final int WIDTH = 190;
    public static final int HEIGHT = 64;

    private static final int GLYPH_W = 5;
    private static final int GLYPH_H = 7;
    private static final Map<Character, String[]> GLYPHS = new HashMap<>();

    static {
        glyph('2', "01110", "10001", "00001", "00010", "00100", "01000", "11111");
        glyph('3', "11110", "00001", "00001", "01110", "00001", "00001", "11110");
        glyph('4', "00010", "00110", "01010", "10010", "11111", "00010", "00010");
        glyph('5', "11111", "10000", "11110", "00001", "00001", "10001", "01110");
        glyph('6', "00110", "01000", "10000", "11110", "10001", "10001", "01110");
        glyph('7', "11111", "00001", "00010", "00100", "01000", "01000", "01000");
        glyph('9', "01110", "10001", "10001", "01111", "00001", "00010", "01100");
        glyph('A', "01110", "10001", "10001", "11111", "10001", "10001", "10001");
        glyph('C', "01110", "10001", "10000", "10000", "10000", "10001", "01110");
        glyph('D', "11110", "10001", "10001", "10001", "10001", "10001", "11110");
        glyph('E', "11111", "10000", "10000", "11110", "10000", "10000", "11111");
        glyph('F', "11111", "10000", "10000", "11110", "10000", "10000", "10000");
        glyph('H', "10001", "10001", "10001", "11111", "10001", "10001", "10001");
        glyph('J', "00111", "00010", "00010", "00010", "00010", "10010", "01100");
        glyph('K', "10001", "10010", "10100", "11000", "10100", "10010", "10001");
        glyph('L', "10000", "10000", "10000", "10000", "10000", "10000", "11111");
        glyph('M', "10001", "11011", "10101", "10101", "10001", "10001", "10001");
        glyph('N', "10001", "11001", "10101", "10011", "10001", "10001", "10001");
        glyph('P', "11110", "10001", "10001", "11110", "10000", "10000", "10000");
        glyph('R', "11110", "10001", "10001", "11110", "10100", "10010", "10001");
        glyph('T', "11111", "00100", "00100", "00100", "00100", "00100", "00100");
        glyph('U', "10001", "10001", "10001", "10001", "10001", "10001", "01110");
        glyph('W', "10001", "10001", "10001", "10101", "10101", "11011", "10001");
        glyph('X', "10001", "10001", "01010", "00100", "01010", "10001", "10001");
        glyph('Y', "10001", "10001", "01010", "00100", "00100", "00100", "00100");
    }

    private CaptchaImageRenderer() {
    }

    private static void glyph(char c, String... rows) {
        if (rows.length != GLYPH_H) throw new IllegalStateException("glyph " + c + " must have " + GLYPH_H + " rows");
        for (String row : rows) {
            if (row.length() != GLYPH_W) throw new IllegalStateException("glyph " + c + " row must be " + GLYPH_W);
        }
        GLYPHS.put(c, rows);
    }

    /** Ky tu nay co hinh de ve khong. */
    public static boolean supports(char c) {
        return GLYPHS.containsKey(Character.toUpperCase(c));
    }

    /** Ve {@code text} (chi gom ky tu trong {@link #ALPHABET}) thanh anh PNG. {@code visual} quyet dinh hinh dang nhieu. */
    public static byte[] png(String text, Random visual) {
        BufferedImage image = render(text, visual);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static BufferedImage render(String text, Random rnd) {
        for (char c : text.toCharArray()) {
            if (!supports(c)) throw new IllegalArgumentException("Khong co hinh cho ky tu '" + c + "'");
        }
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setPaint(new GradientPaint(0, 0, pastel(rnd), WIDTH, HEIGHT, pastel(rnd)));
            g.fillRect(0, 0, WIDTH, HEIGHT);

            // cham nhieu nen
            for (int i = 0; i < 110; i++) {
                g.setColor(new Color(150 + rnd.nextInt(90), 150 + rnd.nextInt(90), 150 + rnd.nextInt(90)));
                double r = 0.8 + rnd.nextDouble() * 1.8;
                g.fill(new Ellipse2D.Double(rnd.nextInt(WIDTH), rnd.nextInt(HEIGHT), r, r));
            }
            // duong nhieu dat duoi chu
            g.setStroke(new BasicStroke(1.2f));
            for (int i = 0; i < 4; i++) {
                g.setColor(new Color(120 + rnd.nextInt(100), 120 + rnd.nextInt(100), 120 + rnd.nextInt(100)));
                g.draw(new Line2D.Double(rnd.nextInt(WIDTH / 4), rnd.nextInt(HEIGHT),
                        WIDTH * 3 / 4 + rnd.nextInt(WIDTH / 4), rnd.nextInt(HEIGHT)));
            }

            drawText(g, text.toUpperCase(), rnd);

            // duong luon song cat ngang chu
            g.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (int line = 0; line < 2; line++) {
                g.setColor(new Color(90 + rnd.nextInt(80), 90 + rnd.nextInt(80), 90 + rnd.nextInt(80), 150));
                double baseY = HEIGHT * (0.3 + 0.4 * rnd.nextDouble());
                double amp = 3 + rnd.nextDouble() * 3;
                double freq = 0.05 + rnd.nextDouble() * 0.06;
                double phase = rnd.nextDouble() * Math.PI * 2;
                double px = 0;
                double py = baseY + amp * Math.sin(phase);
                for (double x = 4; x <= WIDTH; x += 4) {
                    double y = baseY + amp * Math.sin(x * freq + phase);
                    g.draw(new Line2D.Double(px, py, x, y));
                    px = x;
                    py = y;
                }
            }
        } finally {
            g.dispose();
        }
        return image;
    }

    private static void drawText(Graphics2D g, String text, Random rnd) {
        int n = text.length();
        double cell = (WIDTH - 20.0) / n;
        double waveAmp = 1.2 + rnd.nextDouble() * 1.6;
        double waveFreq = 0.05 + rnd.nextDouble() * 0.04;
        double wavePhase = rnd.nextDouble() * Math.PI * 2;
        for (int i = 0; i < n; i++) {
            String[] rows = GLYPHS.get(text.charAt(i));
            double scale = 4.6 + rnd.nextDouble() * 1.2;
            double gw = GLYPH_W * scale;
            double gh = GLYPH_H * scale;
            double cx = 10 + cell * i + cell / 2;
            double cy = HEIGHT / 2.0 + (rnd.nextDouble() - 0.5) * 8;
            g.setColor(Color.getHSBColor(rnd.nextFloat(), 0.55f + rnd.nextFloat() * 0.35f, 0.25f + rnd.nextFloat() * 0.25f));

            AffineTransform saved = g.getTransform();
            g.rotate((rnd.nextDouble() - 0.5) * 0.45, cx, cy);
            for (int row = 0; row < GLYPH_H; row++) {
                for (int col = 0; col < GLYPH_W; col++) {
                    if (rows[row].charAt(col) != '1') continue;
                    double x = cx - gw / 2 + col * scale;
                    double y = cy - gh / 2 + row * scale + waveAmp * Math.sin(x * waveFreq + wavePhase);
                    // +0.8: cac o chong len nhau de khong ho giua cac net khi xoay
                    g.fill(new Rectangle2D.Double(x, y, scale + 0.8, scale + 0.8));
                }
            }
            g.setTransform(saved);
        }
    }

    private static Color pastel(Random rnd) {
        return new Color(215 + rnd.nextInt(40), 215 + rnd.nextInt(40), 215 + rnd.nextInt(40));
    }
}
