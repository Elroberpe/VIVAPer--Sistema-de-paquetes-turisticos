package com.visiontour;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class VisionTourApplication {

	public static void main(String[] args) {
		SpringApplication.run(VisionTourApplication.class, args);
	}

}
