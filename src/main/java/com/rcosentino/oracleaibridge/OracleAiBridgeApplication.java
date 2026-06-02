package com.rcosentino.oracleaibridge;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan   // picks up OracleProperties, DataProperties, etc.
public class OracleAiBridgeApplication {

    public static void main(String[] args) {
        SpringApplication.run(OracleAiBridgeApplication.class, args);
    }
}
