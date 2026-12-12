package com.github.ketanbage282.idempotency_spring_boot_starter.testapp;

import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.github.ketanbage282.idempotency_spring_boot_starter.Idempotent;

@RestController
public class TestController {

    // Count how many times each handler really ran.
    public static final AtomicInteger PAYMENTS = new AtomicInteger();
    public static final AtomicInteger SLOW = new AtomicInteger();
    public static final AtomicInteger FAILING = new AtomicInteger();
    public static final AtomicInteger PLAIN = new AtomicInteger();

    @PostMapping(value = "/payments", produces = "application/json")
    @Idempotent
    public ResponseEntity<String> pay(@RequestBody String body) {
        int id = PAYMENTS.incrementAndGet();
        return ResponseEntity.status(HttpStatus.CREATED).body("{\"id\":" + id + "}");
    }

    @PostMapping(value = "/slow", produces = "application/json")
    @Idempotent
    public ResponseEntity<String> slow(@RequestBody String body) throws InterruptedException {
        int id = SLOW.incrementAndGet();
        Thread.sleep(1500);
        return ResponseEntity.ok("{\"slow\":" + id + "}");
    }

    @PostMapping("/fail")
    @Idempotent
    public String fail(@RequestBody String body) {
        FAILING.incrementAndGet();
        throw new IllegalStateException("boom");
    }

    @PostMapping(value = "/plain", produces = "application/json")
    public String plain(@RequestBody String body) {
        return "{\"plain\":" + PLAIN.incrementAndGet() + "}";
    }
}