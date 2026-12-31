package com.spkf.customwepons;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Servidor HTTP minimo: so entrega o zip atual, em /&lt;hash&gt;.zip. */
public final class PackServer implements AutoCloseable {

    private final HttpServer http;
    private final ExecutorService threads;
    private volatile Pack pack;

    public PackServer(int porta, Pack pack) throws IOException {
        this.pack = pack;
        this.http = HttpServer.create(new InetSocketAddress(porta), 0);
        this.threads = Executors.newFixedThreadPool(4, r -> {
            Thread t = new Thread(r, "CustomWepons-pack");
            t.setDaemon(true);
            return t;
        });
        http.setExecutor(threads);
        http.createContext("/", this::responder);
        http.start();
    }

    public void trocar(Pack novo) {
        this.pack = novo;
    }

    public int porta() {
        return http.getAddress().getPort();
    }

    private void responder(HttpExchange pedido) throws IOException {
        try (pedido) {
            Pack atual = pack;
            boolean get = pedido.getRequestMethod().equals("GET");
            if (!get || !pedido.getRequestURI().getPath().equals("/" + atual.hashHex() + ".zip")) {
                pedido.sendResponseHeaders(get ? 404 : 405, -1);
                return;
            }
            pedido.getResponseHeaders().set("Content-Type", "application/zip");
            pedido.sendResponseHeaders(200, atual.zip().length);
            try (OutputStream out = pedido.getResponseBody()) {
                out.write(atual.zip());
            }
        }
    }

    @Override
    public void close() {
        http.stop(0);
        threads.shutdownNow();
    }
}
