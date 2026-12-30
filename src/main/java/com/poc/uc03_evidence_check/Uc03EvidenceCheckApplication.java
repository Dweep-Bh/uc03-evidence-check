package com.poc.uc03_evidence_check;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.TimeZone;

@SpringBootApplication
public class Uc03EvidenceCheckApplication {

    public static void main(String[] args) {
        // Set the timezone before Spring starts so no -Duser.timezone
        // command-line argument is needed. Override with APP_TIMEZONE.
        String timezone = System.getenv().getOrDefault("APP_TIMEZONE", "Asia/Kolkata");
        TimeZone.setDefault(TimeZone.getTimeZone(timezone));
        SpringApplication.run(Uc03EvidenceCheckApplication.class, args);
    }
}
