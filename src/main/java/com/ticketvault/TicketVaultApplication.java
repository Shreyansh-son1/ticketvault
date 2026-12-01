package com.ticketvault;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.retry.annotation.EnableRetry;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableRetry
@EnableScheduling
public class TicketVaultApplication {
    public static void main(String[] args) {
        SpringApplication.run(TicketVaultApplication.class, args);
    }
}
