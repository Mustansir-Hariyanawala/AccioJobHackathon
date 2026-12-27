package com.dellivery.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.time.ZoneId;
import java.util.TimeZone;

@SpringBootApplication
public class DelliveryBackendApplication {

    static {
        TimeZone.setDefault(TimeZone.getTimeZone(ZoneId.of("Asia/Kolkata")));
    }

    public static void main(String[] args) {
        SpringApplication.run(
            DelliveryBackendApplication.class,
            args
        );
    }
}