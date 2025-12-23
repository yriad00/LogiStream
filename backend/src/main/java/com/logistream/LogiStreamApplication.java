package com.logistream;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class LogiStreamApplication {

    public static void main(String[] args) {
        SpringApplication.run(LogiStreamApplication.class, args);
    }
}
