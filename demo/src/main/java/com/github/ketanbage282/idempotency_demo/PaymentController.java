package com.github.ketanbage282.idempotency_demo;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.github.ketanbage282.idempotency_spring_boot_starter.Idempotent;

@RestController
public class PaymentController {

    private static final Logger log = LoggerFactory.getLogger(PaymentController.class);

    public record PaymentRequest(long amount, String currency) {
    }

    public record Payment(String id, long amount, String currency, String status) {
    }

    @PostMapping("/payments")
    @Idempotent
    public ResponseEntity<Payment> pay(@RequestBody PaymentRequest request) throws InterruptedException {
        log.info(">>> Charging {} {} (this line appears once per Idempotency-Key)",
                request.amount(), request.currency());
        Thread.sleep(3000); // simulate a slow payment provider so a duplicate can arrive mid-request
        Payment payment = new Payment(UUID.randomUUID().toString(), request.amount(),
                request.currency(), "CHARGED");
        return ResponseEntity.status(HttpStatus.CREATED).body(payment);
    }
}