package com.dineaura.util;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CaptchaImageRendererTest {

    @Test
    void everyCharacterOfTheAlphabetHasAGlyphAndConfusableOnesAreExcluded() {
        for (char c : CaptchaImageRenderer.ALPHABET.toCharArray()) {
            assertThat(CaptchaImageRenderer.supports(c)).as("glyph " + c).isTrue();
        }
        // ky tu de nham voi nhau khong nam trong bo ky tu
        assertThat(CaptchaImageRenderer.ALPHABET).doesNotContain("0", "O", "1", "I", "B", "8", "S", "Z", "V", "Q", "G");
        assertThat(CaptchaImageRenderer.ALPHABET.chars().distinct().count()).isEqualTo(25);
        assertThat(CaptchaImageRenderer.ALPHABET).hasSize(25);
        assertThat(CaptchaImageRenderer.supports('O')).isFalse();
    }

    @Test
    void producesAValidPngOfTheExpectedSize() throws IOException {
        byte[] png = CaptchaImageRenderer.png("A3K7P", new Random(1));

        assertThat(png).startsWith((byte) 0x89, (byte) 'P', (byte) 'N', (byte) 'G');
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
        assertThat(image).isNotNull();
        assertThat(image.getWidth()).isEqualTo(CaptchaImageRenderer.WIDTH);
        assertThat(image.getHeight()).isEqualTo(CaptchaImageRenderer.HEIGHT);
    }

    @Test
    void theImageIsNotBlankAndTheNoiseChangesWithTheSeed() throws IOException {
        byte[] a = CaptchaImageRenderer.png("AAAAA", new Random(1));
        byte[] sameSeed = CaptchaImageRenderer.png("AAAAA", new Random(1));
        byte[] otherSeed = CaptchaImageRenderer.png("AAAAA", new Random(2));
        byte[] otherText = CaptchaImageRenderer.png("HHHHH", new Random(1));

        assertThat(sameSeed).isEqualTo(a);
        assertThat(otherSeed).isNotEqualTo(a);
        assertThat(otherText).isNotEqualTo(a);

        // co du nhieu diem toi (chu) chu khong phai anh nen trong
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(a));
        int dark = 0;
        for (int x = 0; x < image.getWidth(); x++) {
            for (int y = 0; y < image.getHeight(); y++) {
                int rgb = image.getRGB(x, y);
                int brightness = ((rgb >> 16 & 0xff) + (rgb >> 8 & 0xff) + (rgb & 0xff)) / 3;
                if (brightness < 110) dark++;
            }
        }
        assertThat(dark).isGreaterThan(300);
    }

    @Test
    void rejectsCharactersThatHaveNoGlyph() {
        assertThatThrownBy(() -> CaptchaImageRenderer.png("AB0DE", new Random(1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    /** Xuat vai anh mau de nhin bang mat: mvn test -Dtest=CaptchaImageRendererTest -Dcaptcha.samples=target/captcha-samples */
    @Test
    void canDumpSampleImagesForEyeballing() throws IOException {
        String dir = System.getProperty("captcha.samples");
        if (dir == null || dir.isBlank()) return;
        Files.createDirectories(Path.of(dir));
        String[] texts = {"A3K7P", "WMN24", "HJRTU", "XY569", "CDEFL"};
        for (int i = 0; i < texts.length; i++) {
            Files.write(Path.of(dir, "sample-" + texts[i] + ".png"), CaptchaImageRenderer.png(texts[i], new Random(i)));
        }
    }
}
