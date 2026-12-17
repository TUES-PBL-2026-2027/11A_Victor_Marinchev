package com.latemeter;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import com.latemeter.model.ServiceTime;

@SpringBootApplication
public class LateMeterApplication {

	public static void main(String[] args) {
		// Приложението работи в зоната на разписанието, независимо от зоната на машината.
		// Трябва да е преди SpringApplication.run: JDBC драйверът праща зоната
		// по подразбиране на JVM към PostgreSQL при всяко свързване.
		TimeZone.setDefault(TimeZone.getTimeZone(ServiceTime.SOFIA));
		SpringApplication.run(LateMeterApplication.class, args);
	}

}
