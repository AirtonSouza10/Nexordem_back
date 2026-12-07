package com.nexordem;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class NexordemBackApplication {

	/** Datas e horas do sistema no horario de Brasilia. */
	public static final String FUSO = "America/Sao_Paulo";

	public static void main(String[] args) {
		TimeZone.setDefault(TimeZone.getTimeZone(FUSO));
		SpringApplication.run(NexordemBackApplication.class, args);
	}

}
