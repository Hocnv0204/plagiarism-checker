package com.plagiarismchecker;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class PlagiarismCheckerApplication {

    public static void main(String[] args) {
        SpringApplication.run(PlagiarismCheckerApplication.class, args);
    }
}
