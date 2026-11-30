package service;

import application.Car;
import application.Customer;
import application.RepairOrder;
import repository.InMemoryRepairRepository;
import repository.RepairRepository;

// 🆕 ДОБАВЛЕНО: Импорты для работы с метриками Micrometer
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.prometheus.PrometheusConfig;
import io.micrometer.prometheus.PrometheusMeterRegistry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AutoService {
    private static final Logger LOGGER = LoggerFactory.getLogger(AutoService.class);
    private final RepairRepository repository;

    // 🆕 ДОБАВЛЕНО: Объявление счетчиков (Counters) для мониторинга
    private final Counter ordersTotal;
    private final Counter ordersSuccessTotal;
    private final Counter ordersErrorTotal;

    // 🔄 ИЗМЕНЕНО: В конструктор добавлен параметр MeterRegistry для регистрации метрик
    public AutoService(RepairRepository repository, MeterRegistry meterRegistry) {
        this.repository = repository;

        // 🆕 ДОБАВЛЕНО: Инициализация и регистрация метрик в реестре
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

    public void createOrder(RepairOrder order) {
        // 🆕 ДОБАВЛЕНО: Увеличиваем общее количество попыток при каждом вызове метода
        ordersTotal.increment();

        LOGGER.info("Создание нового заказа на обслуживание: автомобиль {} [{}], клиент: {}, описание: {}",
                order.getCar().getBrand(),
                order.getCar().getPlate(),
                order.getCustomer().getName(),
                order.getDescription());

        // 🆕 ДОБАВЛЕНО: Имитация проверки валидности (для демонстрации счетчика ошибок)
        if (order.getDescription() == null || order.getDescription().trim().isEmpty()) {
            ordersErrorTotal.increment(); // 🆕 Увеличиваем счетчик ошибок
            LOGGER.error("Попытка создать заказ без описания работ");
            throw new IllegalArgumentException("Описание работ не может быть пустым");
        }

        repository.save(order);

        // 🆕 ДОБАВЛЕНО: Увеличиваем счетчик успешных операций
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

    public RepairOrder findOrder(int id) {
        RepairOrder order = repository.findById(id);
        if (order == null) {
            LOGGER.warn("Заказ №{} не найден в репозитории", id);
        } else {
            LOGGER.debug("Заказ №{} успешно найден", id);
        }
        return order;
    }

    public static void main(String[] args) throws Exception {
        // 🆕 ДОБАВЛЕНО: 1. Создаем реестр метрик Prometheus
        PrometheusMeterRegistry registry = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);

        // 🆕 ДОБАВЛЕНО: 2. Запускаем HTTP-сервер для отдачи метрик по адресу /metrics
        // (Убедитесь, что класс MetricsServer создан в том же пакете, код ниже)
        MetricsServer metricsServer = new MetricsServer(registry);
        metricsServer.start(8081);

        RepairRepository repository = new InMemoryRepairRepository();

        // 🔄 ИЗМЕНЕНО: 3. Передаем registry в конструктор сервиса
        AutoService service = new AutoService(repository, registry);

        Car car = new Car("Toyota", "Camry", "А123БВ");
        Customer customer = new Customer(1, "Иван");

        // 🟢 СЦЕНАРИЙ 1: Успешная операция (увеличит ordersTotal и ordersSuccessTotal)
        RepairOrder order = new RepairOrder(1, car, customer, "Замена масла");
        service.createOrder(order);

        System.out.println("Создан заказ: " + service.findOrder(1));
        service.changeStatus(1, "IN_PROGRESS");
        service.markRepairDone(1);
        service.changeStatus(1, "COMPLETED");
        System.out.println("Заказ успешно завершен: " + service.findOrder(1));

        // 🔴 СЦЕНАРИЙ 2: Ошибочная операция (увеличит ordersTotal и ordersErrorTotal)
        System.out.println("\n--- Попытка создать некорректный заказ ---");
        try {
            RepairOrder badOrder = new RepairOrder(2, car, customer, ""); // Пустое описание
            service.createOrder(badOrder);
        } catch (IllegalArgumentException e) {
            LOGGER.warn("Ожидаемая ошибка перехвачена: {}", e.getMessage());
        }

        System.out.println("\n✅ Приложение работает. Метрики доступны по адресу: http://localhost:8081/metrics");
    }
}