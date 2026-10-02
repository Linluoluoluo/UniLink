package com.unilink.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class UniLinkServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(UniLinkServerApplication.class, args);
    }
}
