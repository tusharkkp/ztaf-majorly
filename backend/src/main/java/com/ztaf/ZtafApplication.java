package com.ztaf;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.TimeZone;

@SpringBootApplication
@EnableScheduling
public class ZtafApplication {

    public static void main(String[] args) {
        // Ensure PostgreSQL JDBC never sends legacy JVM zone aliases such as Asia/Calcutta.
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(ZtafApplication.class, args);
    }
}
