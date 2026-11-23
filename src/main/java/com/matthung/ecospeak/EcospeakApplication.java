package com.matthung.ecospeak;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class EcospeakApplication {

    public static void main(String[] args) {
        SpringApplication.run(EcospeakApplication.class, args);
    }
}
