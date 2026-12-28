package service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.Properties;

public class ApplicationConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger(ApplicationConfig.class);

    private final String environment;
    private final String appName;
    private final int maxWorkPosts;
    private final int serviceSlotDuration;
    private final String secretKey;

    /**
     * Основной конструктор: загружает конфигурацию из файла.
     * Бросает IOException, если файл не найден.
     */
    public ApplicationConfig(String configPath) throws IOException {
        LOGGER.info("Загрузка конфигурации из файла: {}", configPath);

        Properties properties = new Properties();
        try (FileInputStream fis = new FileInputStream(configPath)) {
            properties.load(fis);
        } catch (IOException e) {
            LOGGER.error("Не удалось открыть файл конфигурации: {}", configPath);
            throw new IOException("Файл конфигурации не найден: " + configPath, e);
        }

        this.environment = getRequiredProperty(properties, "app.environment");
        this.appName = getRequiredProperty(properties, "app.name");
        this.secretKey = getRequiredProperty(properties, "app.secret.key");
        this.maxWorkPosts = getRequiredPositiveInt(properties, "max.work.posts");
        this.serviceSlotDuration = getRequiredPositiveInt(properties, "service.slot.duration");

        validateEnvironment(environment);

        LOGGER.info("Конфигурация успешно загружена: environment={}, maxWorkPosts={}, slotDuration={}",
                environment, maxWorkPosts, serviceSlotDuration);
    }

    /**
     * 🆕 Конструктор для тестов: принимает значения напрямую.
     * НЕ бросает IOException — файл не читается!
     */
    public ApplicationConfig(int maxWorkPosts, int serviceSlotDuration, String environment, String secretKey) {
        this.maxWorkPosts = maxWorkPosts;
        this.serviceSlotDuration = serviceSlotDuration;
        this.environment = environment;
        this.secretKey = secretKey;
        this.appName = "AutoService";
    }

    private String getRequiredProperty(Properties properties, String key) {
        String value = properties.getProperty(key);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("Обязательный параметр отсутствует: " + key);
        }
        return value.trim();
    }

    private int getRequiredPositiveInt(Properties properties, String key) {
        String value = properties.getProperty(key);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("Обязательный параметр отсутствует: " + key);
        }
        try {
            int intValue = Integer.parseInt(value.trim());
            if (intValue <= 0) {
                throw new IllegalArgumentException(
                        "Параметр " + key + " должен быть положительным, получено: " + intValue);
            }
            return intValue;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(
                    "Параметр " + key + " должен быть числом, получено: '" + value + "'");
        }
    }

    private void validateEnvironment(String env) {
        if (!env.equals("dev") && !env.equals("test")) {
            throw new IllegalArgumentException(
                    "Неподдерживаемое окружение: '" + env + "'. Допустимые значения: dev, test");
        }
    }

    public String getEnvironment() { return environment; }
    public String getAppName() { return appName; }
    public int getMaxWorkPosts() { return maxWorkPosts; }
    public int getServiceSlotDuration() { return serviceSlotDuration; }
    public String getSecretKey() { return secretKey; }

    @Override
    public String toString() {
        return "ApplicationConfig{" +
                "environment='" + environment + '\'' +
                ", maxWorkPosts=" + maxWorkPosts +
                ", serviceSlotDuration=" + serviceSlotDuration +
                '}';
    }
}