package service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

public class ApplicationConfigTests {

    @TempDir
    Path tempDir;

    private File createConfigFile(String content) throws IOException {
        File file = tempDir.resolve("test.properties").toFile();
        try (FileWriter writer = new FileWriter(file)) {
            writer.write(content);
        }
        return file;
    }

    @Test
    public void testValidDevConfig() throws IOException {
        File config = createConfigFile(
                "app.environment=dev\n" +
                        "app.name=AutoService\n" +
                        "max.work.posts=2\n" +
                        "service.slot.duration=30\n" +
                        "app.secret.key=DEV-KEY"
        );
        ApplicationConfig cfg = new ApplicationConfig(config.getAbsolutePath());
        assertEquals("dev", cfg.getEnvironment());
        assertEquals(2, cfg.getMaxWorkPosts());
        assertEquals(30, cfg.getServiceSlotDuration());
        assertEquals("DEV-KEY", cfg.getSecretKey());
    }

    @Test
    public void testValidTestConfig() throws IOException {
        File config = createConfigFile(
                "app.environment=test\n" +
                        "app.name=AutoService\n" +
                        "max.work.posts=5\n" +
                        "service.slot.duration=60\n" +
                        "app.secret.key=TEST-KEY"
        );
        ApplicationConfig cfg = new ApplicationConfig(config.getAbsolutePath());
        assertEquals("test", cfg.getEnvironment());
        assertEquals(5, cfg.getMaxWorkPosts());
    }

    @Test
    public void testMissingRequiredParameter() throws IOException {
        File config = createConfigFile(
                "app.environment=dev\n" +
                        "service.slot.duration=30\n" +
                        "app.secret.key=KEY"
        );
        // ✅ Просто проверяем, что исключение брошено (без проверки текста)
        assertThrows(IllegalArgumentException.class,
                () -> new ApplicationConfig(config.getAbsolutePath()));
    }

    @Test
    public void testNonNumericValue() throws IOException {
        File config = createConfigFile(
                "app.environment=dev\n" +
                        "max.work.posts=abc\n" +
                        "service.slot.duration=30\n" +
                        "app.secret.key=KEY"
        );
        assertThrows(IllegalArgumentException.class,
                () -> new ApplicationConfig(config.getAbsolutePath()));
    }

    @Test
    public void testNegativeValue() throws IOException {
        File config = createConfigFile(
                "app.environment=dev\n" +
                        "max.work.posts=-5\n" +
                        "service.slot.duration=30\n" +
                        "app.secret.key=KEY"
        );
        assertThrows(IllegalArgumentException.class,
                () -> new ApplicationConfig(config.getAbsolutePath()));
    }

    @Test
    public void testUnsupportedEnvironment() throws IOException {
        File config = createConfigFile(
                "app.environment=production\n" +
                        "max.work.posts=2\n" +
                        "service.slot.duration=30\n" +
                        "app.secret.key=KEY"
        );
        assertThrows(IllegalArgumentException.class,
                () -> new ApplicationConfig(config.getAbsolutePath()));
    }

    @Test
    public void testFileNotFound() {
        assertThrows(IOException.class,
                () -> new ApplicationConfig("nonexistent/path/config.properties"));
    }
}