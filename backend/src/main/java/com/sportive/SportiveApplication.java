package com.sportive;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class SportiveApplication {

	public static void main(String[] args) {
		SpringApplication.run(SportiveApplication.class, args);
	}
}
