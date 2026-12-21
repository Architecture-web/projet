package com.skillquest.jobboard;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class JobBoardServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(JobBoardServiceApplication.class, args);
    }
}
