package com.latemeter;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class LateMeterApplication {

	/** Зона на приложението, независимо от зоната на машината. */
	public static final String APP_TIME_ZONE = "Europe/Sofia";

	public static void main(String[] args) {
		// Трябва да е преди SpringApplication.run: JDBC драйверът праща зоната
		// по подразбиране на JVM към PostgreSQL при всяко свързване.
		TimeZone.setDefault(TimeZone.getTimeZone(APP_TIME_ZONE));
		SpringApplication.run(LateMeterApplication.class, args);
	}

}
