package com.chessplatform.cip;

import org.springframework.boot.SpringApplication;

public class TestCipBackendApplication {

	public static void main(String[] args) {
		SpringApplication.from(CipBackendApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
