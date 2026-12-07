package com.nexordem;

import org.springframework.boot.SpringApplication;

public class TestNexordemBackApplication {

	public static void main(String[] args) {
		SpringApplication.from(NexordemBackApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
