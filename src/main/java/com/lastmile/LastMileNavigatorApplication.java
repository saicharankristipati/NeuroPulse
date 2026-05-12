package com.lastmile;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class LastMileNavigatorApplication {

    public static void main(String[] args) {
        SpringApplication.run(LastMileNavigatorApplication.class, args);
    }
}
