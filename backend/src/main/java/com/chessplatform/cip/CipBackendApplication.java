package com.chessplatform.cip;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class CipBackendApplication {

	public static void main(String[] args) {
		SpringApplication.run(CipBackendApplication.class, args);
	}
}