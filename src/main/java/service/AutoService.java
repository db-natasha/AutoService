package service;

import application.Car;
import application.Customer;
import application.RepairOrder;
import repository.InMemoryRepairRepository;
import repository.RepairRepository;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.prometheus.PrometheusConfig;
import io.micrometer.prometheus.PrometheusMeterRegistry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AutoService {
    private static final Logger LOGGER = LoggerFactory.getLogger(AutoService.class);
    private final RepairRepository repository;
    private final Counter ordersTotal;
    private final Counter ordersSuccessTotal;
    private final Counter ordersErrorTotal;

    // 🆕 ЛР7: Поле конфигурации
    private final ApplicationConfig config;
    private int activeOrders = 0;

    /**
     * Основной конструктор с конфигурацией (для продакшн-запуска).
     */
    public AutoService(RepairRepository repository, MeterRegistry meterRegistry, ApplicationConfig config) {
        this.repository = repository;
        this.config = config;

        LOGGER.info("Инициализация AutoService в окружении: {}", config.getEnvironment());
        LOGGER.info("Максимальное количество рабочих постов: {}", config.getMaxWorkPosts());
        LOGGER.info("Продолжительность слота обслуживания: {} мин", config.getServiceSlotDuration());

        this.ordersTotal = Counter.builder("auto_service_orders_total")
                .description("Общее количество попыток создания заказа")
                .register(meterRegistry);

        this.ordersSuccessTotal = Counter.builder("auto_service_orders_success_total")
                .description("Количество успешно созданных заказов")
                .register(meterRegistry);

        this.ordersErrorTotal = Counter.builder("auto_service_orders_error_total")
                .description("Количество ошибок при создании заказа")
                .register(meterRegistry);
    }

    /**
     * Вспомогательный конструктор для тестов (без конфигурации, использует значения по умолчанию).
     * Сохранён для обратной совместимости с существующими тестами ЛР №6.
     */
    public AutoService(RepairRepository repository, MeterRegistry meterRegistry) {
        this(repository, meterRegistry, new ApplicationConfig(5, 60, "test", "test-secret"));
    }

    public void createOrder(RepairOrder order) {
        ordersTotal.increment();

        // 🆕 ЛР7: Проверка лимита рабочих постов из конфигурации
        if (activeOrders >= config.getMaxWorkPosts()) {
            ordersErrorTotal.increment();
            LOGGER.error("Отказ в создании заказа: все {} рабочие посты заняты", config.getMaxWorkPosts());
            throw new IllegalStateException(
                    "Все рабочие посты заняты (лимит: " + config.getMaxWorkPosts() + ")");
        }

        LOGGER.info("Создание нового заказа на обслуживание: автомобиль {} [{}], клиент: {}, описание: {}",
                order.getCar().getBrand(),
                order.getCar().getPlate(),
                order.getCustomer().getName(),
                order.getDescription());

        if (order.getDescription() == null || order.getDescription().trim().isEmpty()) {
            ordersErrorTotal.increment();
            LOGGER.error("Попытка создать заказ без описания работ");
            throw new IllegalArgumentException("Описание работ не может быть пустым");
        }

        repository.save(order);
        activeOrders++;
        ordersSuccessTotal.increment();
        LOGGER.info("Заказ №{} успешно создан", order.getId());
    }

    public void markRepairDone(int id) {
        LOGGER.info("Отметка о выполнении ремонта для заказа №{}", id);
        RepairOrder order = repository.findById(id);
        if (order == null) {
            LOGGER.error("Попытка отметить несуществующий заказ №{} как выполненный", id);
            throw new IllegalArgumentException("Заказ не найден");
        }
        order.setRepairDone(true);
        activeOrders--;  // 🆕 освобождаем пост
        LOGGER.info("Заказ №{} отмечен как выполненный", id);
    }

    public void changeStatus(int id, String newStatus) {
        RepairOrder order = repository.findById(id);
        if (order == null) {
            LOGGER.error("Попытка изменить статус несуществующего заказа №{}", id);
            throw new IllegalArgumentException("Заказ не найден");
        }

        LOGGER.info("Изменение статуса заказа №{} с {} на {}", id, order.getStatus(), newStatus);

        if (order.getStatus().equals("COMPLETED")) {
            LOGGER.warn("Попытка изменить завершенный заказ №{}", id);
            throw new IllegalStateException("Нельзя изменить завершённый заказ");
        }

        if (newStatus.equals("COMPLETED") && !order.isRepairDone()) {
            LOGGER.warn("Попытка завершить заказ №{} без выполнения ремонта", id);
            throw new IllegalStateException("Нельзя завершить заказ: ремонт не выполнен");
        }
        order.setStatus(newStatus);
        LOGGER.info("Статус заказа №{} успешно изменен на {}", id, newStatus);
    }

    /**
     * 🆕 ЛР7: Административная операция изменения статуса с проверкой секретного ключа.
     * Использует секрет из конфигурации (в реальном проекте — из Jenkins Credentials).
     */
    public void changeStatusWithSecret(int id, String newStatus, String providedSecret) {
        LOGGER.info("Попытка изменить статус заказа №{} с предоставленным ключом", id);

        if (providedSecret == null || !providedSecret.equals(config.getSecretKey())) {
            LOGGER.error("Отказ в изменении статуса: неверный секретный ключ");
            throw new SecurityException("Неверный секретный ключ для административной операции");
        }

        changeStatus(id, newStatus);
        LOGGER.info("Статус заказа №{} изменён администратором (окружение: {})", id, config.getEnvironment());
    }

    public RepairOrder findOrder(int id) {
        RepairOrder order = repository.findById(id);
        if (order == null) {
            LOGGER.warn("Заказ №{} не найден в репозитории", id);
        } else {
            LOGGER.debug("Заказ №{} успешно найден", id);
        }
        return order;
    }

    // 🆕 ЛР7: Геттер для конфигурации (нужен для тестов)
    public ApplicationConfig getConfig() {
        return config;
    }

    public static void main(String[] args) throws Exception {
        // 🆕 ЛР7: Режим только проверки конфигурации (без запуска сервера)
        if (args.length > 0 && args[0].equals("--validate-only")) {
            String configPath = resolveConfigPath(args);
            LOGGER.info("Режим проверки конфигурации: {}", configPath);
            ApplicationConfig config = new ApplicationConfig(configPath);
            LOGGER.info("✅ Конфигурация корректна: {}", config);
            return;
        }

        // 🆕 ЛР7: Определяем путь к конфигурации
        String configPath = resolveConfigPath(args);
        LOGGER.info("Используемая конфигурация: {}", configPath);

        // 🆕 ЛР7: Загружаем конфигурацию
        ApplicationConfig config = new ApplicationConfig(configPath);

        // Создаём реестр метрик
        PrometheusMeterRegistry registry = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);
        MetricsServer metricsServer = new MetricsServer(registry);
        metricsServer.start(8081);

        RepairRepository repository = new InMemoryRepairRepository();
        AutoService service = new AutoService(repository, registry, config);

        Car car = new Car("Toyota", "Camry", "А123БВ");
        Customer customer = new Customer(1, "Иван");

        // 🆕 ЛР7: Демонстрация работы с конфигурацией
        LOGGER.info("=== Демонстрация работы с окружением: {} ===", config.getEnvironment());
        LOGGER.info("Лимит рабочих постов: {}", config.getMaxWorkPosts());
        LOGGER.info("Длительность слота: {} мин", config.getServiceSlotDuration());

        // Создаём заказы до заполнения всех постов + один лишний (должен быть отклонён)
        int attemptCount = config.getMaxWorkPosts() + 1;
        for (int i = 1; i <= attemptCount; i++) {
            try {
                RepairOrder order = new RepairOrder(i, car, customer, "Заказ №" + i);
                service.createOrder(order);
                LOGGER.info("Заказ №{} успешно создан", i);
            } catch (IllegalStateException e) {
                LOGGER.warn("Заказ №{} отклонён: {}", i, e.getMessage());
            }
        }

        // 🆕 ЛР7: Демонстрация использования секрета
        LOGGER.info("=== Демонстрация секретного ключа ===");
        try {
            service.changeStatusWithSecret(1, "IN_PROGRESS", config.getSecretKey());
            LOGGER.info("✅ Статус изменён с правильным ключом");
        } catch (SecurityException e) {
            LOGGER.error("❌ Ошибка: {}", e.getMessage());
        }

        try {
            service.changeStatusWithSecret(1, "COMPLETED", "WRONG-KEY");
        } catch (SecurityException e) {
            LOGGER.warn("⚠️ Попытка с неверным ключом отклонена: {}", e.getMessage());
        }

        System.out.println("\n✅ Приложение работает. Конфигурация: " + configPath);
        System.out.println("Метрики: http://localhost:8081/metrics");
    }

    /**
     * 🆕 ЛР7: Определяет путь к файлу конфигурации.
     * Приоритет: системное свойство app.config > переменная окружения APP_CONFIG > default (dev).
     */
    private static String resolveConfigPath(String[] args) {
        // 1. Проверяем системное свойство Java (-Dapp.config=...)
        String configPath = System.getProperty("app.config");
        if (configPath != null && !configPath.isEmpty()) {
            return configPath;
        }

        // 2. Проверяем переменную окружения
        configPath = System.getenv("APP_CONFIG");
        if (configPath != null && !configPath.isEmpty()) {
            return configPath;
        }

        // 3. Значение по умолчанию
        LOGGER.warn("Конфигурация не указана, используется config/dev.properties по умолчанию");
        return "config/dev.properties";
    }
}