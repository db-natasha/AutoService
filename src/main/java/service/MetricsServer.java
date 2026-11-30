package service;

import com.sun.net.httpserver.HttpServer;
import io.micrometer.prometheus.PrometheusConfig;
import io.micrometer.prometheus.PrometheusMeterRegistry;
import java.io.OutputStream;
import java.net.InetSocketAddress;

public class MetricsServer {
    private final PrometheusMeterRegistry registry;

    public MetricsServer(PrometheusMeterRegistry registry) {
        this.registry = registry;
    }

    public void start(int port) throws Exception {
        // Создаем встроенный HTTP-сервер Java
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);

        // Настраиваем endpoint /metrics для Prometheus
        server.createContext("/metrics", exchange -> {
            // Получаем все метрики в текстовом формате Prometheus
            String metrics = registry.scrape();
            exchange.getResponseHeaders().add("Content-Type", "text/plain; version=0.0.4; charset=utf-8");
            exchange.sendResponseHeaders(200, metrics.getBytes().length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(metrics.getBytes());
            }
        });

        server.start();
        System.out.println("📊 Metrics server started on port " + port);
    }
}