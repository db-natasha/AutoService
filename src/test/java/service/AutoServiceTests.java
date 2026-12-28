package service;

import application.Car;
import application.Customer;
import application.RepairOrder;
import repository.InMemoryRepairRepository;
import repository.RepairRepository;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class AutoServiceTests {

    private AutoService service;
    private RepairRepository repository;
    private MeterRegistry meterRegistry;

    /**
     * setUp() использует вспомогательный конструктор AutoService(repository, meterRegistry),
     * который создаёт тестовую конфигурацию с лимитом 5 постов.
     * Этого достаточно для существующих тестов ЛР №4-6.
     */
    @BeforeEach
    public void setUp() {
        repository = new InMemoryRepairRepository();
        meterRegistry = new SimpleMeterRegistry();
        service = new AutoService(repository, meterRegistry);
    }

    // =============================================
    // ТЕСТЫ ЛР №4-6 (без изменений)
    // =============================================

    @Test
    public void testCreateAndCompleteOrder() {
        Car car = new Car("Toyota", "Camry", "А123БВ");
        Customer customer = new Customer(1, "Иван");
        RepairOrder order = new RepairOrder(1, car, customer, "Замена масла");
        service.createOrder(order);
        service.changeStatus(1, "IN_PROGRESS");
        service.markRepairDone(1);
        service.changeStatus(1, "COMPLETED");
        assertEquals("COMPLETED", service.findOrder(1).getStatus());
        assertTrue(service.findOrder(1).isRepairDone());
    }

    @Test
    public void testCannotChangeCompletedOrder() {
        Car car = new Car("BMW", "X5", "Б222ВВ");
        Customer customer = new Customer(2, "Пётр");
        RepairOrder order = new RepairOrder(2, car, customer, "Ремонт двигателя");
        service.createOrder(order);
        service.changeStatus(2, "IN_PROGRESS");
        service.markRepairDone(2);
        service.changeStatus(2, "COMPLETED");
        IllegalStateException exception = assertThrows(IllegalStateException.class, () -> {
            service.changeStatus(2, "IN_PROGRESS");
        });
        assertEquals("Нельзя изменить завершённый заказ", exception.getMessage());
    }

    @Test
    public void testCannotCompleteWithoutRepairDone() {
        Car car = new Car("Audi", "A6", "В333СС");
        Customer customer = new Customer(3, "Анна");
        RepairOrder order = new RepairOrder(3, car, customer, "Замена тормозов");
        service.createOrder(order);
        service.changeStatus(3, "IN_PROGRESS");
        IllegalStateException exception = assertThrows(IllegalStateException.class, () -> {
            service.changeStatus(3, "COMPLETED");
        });
        assertEquals("Нельзя завершить заказ: ремонт не выполнен", exception.getMessage());
    }

    @Test
    public void testOrderNotFound() {
        RepairOrder notFoundOrder = service.findOrder(999);
        assertNull(notFoundOrder);
    }

    // =============================================
    // 🆕 ТЕСТЫ ЛР №7: влияние конфигурации
    // =============================================

    /**
     * Тест с конфигурацией dev (лимит 2 поста).
     * Проверяет, что после создания 2 заказов третий отклоняется.
     */
    @Test
    public void testDevConfigLimitsWorkPosts() {
        // 🆕 Создаём сервис с dev-конфигурацией (лимит 2 поста)
        ApplicationConfig devConfig = new ApplicationConfig(2, 30, "dev", "DEV-SECRET");
        AutoService devService = new AutoService(repository, meterRegistry, devConfig);

        Car car = new Car("Toyota", "Camry", "А123БВ");
        Customer customer = new Customer(1, "Иван");

        // Первые 2 заказа должны создаться успешно
        RepairOrder order1 = new RepairOrder(1, car, customer, "Замена масла");
        assertDoesNotThrow(() -> devService.createOrder(order1));

        RepairOrder order2 = new RepairOrder(2, car, customer, "Диагностика");
        assertDoesNotThrow(() -> devService.createOrder(order2));

        // Третий заказ должен быть отклонён (все посты заняты)
        RepairOrder order3 = new RepairOrder(3, car, customer, "Ремонт");
        IllegalStateException exception = assertThrows(IllegalStateException.class, () -> {
            devService.createOrder(order3);
        });
        assertTrue(exception.getMessage().contains("рабочие посты заняты"));
        assertTrue(exception.getMessage().contains("2"));  // лимит dev
    }

    /**
     * Тест с конфигурацией test (лимит 5 постов).
     * Проверяет, что лимит действительно другой, чем в dev.
     */
    @Test
    public void testTestConfigAllowsMoreOrders() {
        // 🆕 Создаём сервис с test-конфигурацией (лимит 5 постов)
        ApplicationConfig testConfig = new ApplicationConfig(5, 60, "test", "TEST-SECRET");
        AutoService testService = new AutoService(repository, meterRegistry, testConfig);

        Car car = new Car("BMW", "X5", "Б222ВВ");
        Customer customer = new Customer(2, "Пётр");

        // Создаём 5 заказов — все должны пройти
        for (int i = 1; i <= 5; i++) {
            RepairOrder order = new RepairOrder(i, car, customer, "Заказ №" + i);
            assertDoesNotThrow(() -> testService.createOrder(order),
                    "Заказ №" + i + " должен быть создан при лимите 5");
        }

        // Шестой заказ должен быть отклонён
        RepairOrder order6 = new RepairOrder(6, car, customer, "Лишний");
        IllegalStateException exception = assertThrows(IllegalStateException.class, () -> {
            testService.createOrder(order6);
        });
        assertTrue(exception.getMessage().contains("5"));  // лимит test
    }

    /**
     * 🆕 Тест проверки секретного ключа — правильный ключ.
     */
    @Test
    public void testChangeStatusWithCorrectSecret() {
        ApplicationConfig config = new ApplicationConfig(5, 60, "test", "MY-SECRET-KEY");
        AutoService secretService = new AutoService(repository, meterRegistry, config);

        Car car = new Car("Audi", "A6", "В333СС");
        Customer customer = new Customer(3, "Анна");
        RepairOrder order = new RepairOrder(1, car, customer, "Ремонт");
        secretService.createOrder(order);

        // С правильным ключом операция должна пройти
        assertDoesNotThrow(() -> {
            secretService.changeStatusWithSecret(1, "IN_PROGRESS", "MY-SECRET-KEY");
        });
        assertEquals("IN_PROGRESS", secretService.findOrder(1).getStatus());
    }

    /**
     * 🆕 Тест проверки секретного ключа — неправильный ключ.
     */
    @Test
    public void testChangeStatusWithWrongSecret() {
        ApplicationConfig config = new ApplicationConfig(5, 60, "test", "MY-SECRET-KEY");
        AutoService secretService = new AutoService(repository, meterRegistry, config);

        Car car = new Car("Audi", "A6", "В333СС");
        Customer customer = new Customer(3, "Анна");
        RepairOrder order = new RepairOrder(1, car, customer, "Ремонт");
        secretService.createOrder(order);

        // С неправильным ключом должно выбросить SecurityException
        SecurityException exception = assertThrows(SecurityException.class, () -> {
            secretService.changeStatusWithSecret(1, "IN_PROGRESS", "WRONG-KEY");
        });
        assertTrue(exception.getMessage().contains("Неверный секретный ключ"));

        // Статус не должен измениться
        assertNotEquals("IN_PROGRESS", secretService.findOrder(1).getStatus());
    }
}