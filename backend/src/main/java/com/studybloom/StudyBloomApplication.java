package com.studybloom;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class StudyBloomApplication {

    public static void main(String[] args) {
        SpringApplication.run(StudyBloomApplication.class, args);
    }
}
