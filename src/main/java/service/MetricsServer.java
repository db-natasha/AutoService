package service;

import com.sun.net.httpserver.HttpServer;
import io.micrometer.prometheus.PrometheusConfig;
import io.micrometer.prometheus.PrometheusMeterRegistry;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;

public class MetricsServer {
    private final PrometheusMeterRegistry registry;

    public MetricsServer(PrometheusMeterRegistry registry) {
        this.registry = registry;
    }

    public void start(int port) throws Exception {
        ServerSocket probe = new ServerSocket();
        probe.setReuseAddress(true);
        probe.bind(new InetSocketAddress(port));
        probe.close();

        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);

        server.createContext("/metrics", exchange -> {
            String metrics = registry.scrape();
            exchange.getResponseHeaders().add("Content-Type", "text/plain; version=0.0.4; charset=utf-8");
            exchange.sendResponseHeaders(200, metrics.getBytes().length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(metrics.getBytes());
            }
        });

        server.start();
        System.out.println("Metrics server started on port " + port);
    }
}