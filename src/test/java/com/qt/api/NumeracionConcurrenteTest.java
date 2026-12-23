package com.qt.api;

import static com.qt.api.ApiDePrueba.boleta;
import static com.qt.api.ApiDePrueba.emitir;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.quarkus.test.junit.QuarkusTest;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
class NumeracionConcurrenteTest {

    private static final int SIMULTANEAS = 20;

    @BeforeEach
    void preparar() {
        ApiDePrueba.prepararEmisor();
        ApiDePrueba.prepararSerie("03", "B003");
    }

    @Test
    void emisionesSimultaneasNoRepitenNiSaltanNumeros() throws Exception {
        CountDownLatch salida = new CountDownLatch(1);
        Callable<String> emision = () -> {
            salida.await();
            return emitir(UUID.randomUUID().toString(), boleta("B003", "10.00")).statusCode(201).extract().path("numero");
        };

        List<Integer> correlativos = new ArrayList<>();
        ExecutorService hilos = Executors.newFixedThreadPool(SIMULTANEAS);
        try {
            List<Future<String>> pendientes = IntStream.range(0, SIMULTANEAS).mapToObj(i -> hilos.submit(emision)).toList();
            salida.countDown();
            for (Future<String> pendiente : pendientes) {
                String numero = pendiente.get(1, TimeUnit.MINUTES);
                correlativos.add(Integer.parseInt(numero.substring("B003-".length())));
            }
        } finally {
            hilos.shutdownNow();
        }

        assertEquals(IntStream.rangeClosed(1, SIMULTANEAS).boxed().toList(), correlativos.stream().sorted().toList());
    }
}
