package com.aieng.medhelp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class MedHelpApplication {

    public static void main(String[] args) {
        SpringApplication.run(MedHelpApplication.class, args);
    }
}
