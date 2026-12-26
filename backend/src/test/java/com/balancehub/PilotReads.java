package com.balancehub;

import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.assertThat;

final class PilotReads {
    private static final List<String> ROUTES = List.of("dashboard", "expenses", "settlements",
            "wallet/transactions", "notifications/unread-count", "activity");

    static void measure(int port, String[] participants) throws Exception {
        assertThat(participants).hasSize(6);
        try (var pool=Executors.newFixedThreadPool(6); var client=HttpClient.newHttpClient()) {
            for (String route: ROUTES) {
                var calls = new ArrayList<Callable<Long>>();
                for (String token: participants) {
                    var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/"+route))
                            .timeout(Duration.ofSeconds(10)).header("Authorization",token)
                            .header("X-BalanceHub","1").header("Origin","http://127.0.0.1:5173").build();
                    calls.add(() -> {
                        long start = System.nanoTime();
                        var response = client.send(request,HttpResponse.BodyHandlers.discarding());
                        long elapsed = System.nanoTime()-start;
                        assertThat(response.statusCode()).as(route).isEqualTo(200);
                        assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
                        return elapsed;
                    });
                }
                var samples = new ArrayList<Long>();
                for (int round=0; round<=10; round++) {
                    for (var result:pool.invokeAll(calls)) {
                        long elapsed = result.get();
                        if (round>0) samples.add(elapsed);
                    }
                }
                Collections.sort(samples);
                long p95 = samples.get((samples.size()*95+99)/100-1);
                System.out.printf("MP-013 GET %s n=%d p95=%d us target=%s%n",route,samples.size(),
                        TimeUnit.NANOSECONDS.toMicros(p95),p95<500_000_000L?"PASS":"MISS");
            }
        }
    }
}
