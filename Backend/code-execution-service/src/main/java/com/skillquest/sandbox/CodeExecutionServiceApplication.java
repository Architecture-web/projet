package com.skillquest.sandbox;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableDiscoveryClient   // enregistrement dans Eureka
@EnableAsync             // POST /submit : evaluation en tache de fond (202 Accepted)
@EnableFeignClients      // clients REST declaratifs (OpenFeign) vers les autres microservices
public class CodeExecutionServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(CodeExecutionServiceApplication.class, args);
    }
}
