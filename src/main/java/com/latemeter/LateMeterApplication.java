package com.latemeter;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import com.latemeter.model.ServiceTime;

@SpringBootApplication
public class LateMeterApplication {

	public static void main(String[] args) {
		// The application runs in the timetable's time zone, whatever the machine's zone is.
		// This must happen before SpringApplication.run: the JDBC driver sends the JVM's
		// default zone to PostgreSQL on every connection.
		TimeZone.setDefault(TimeZone.getTimeZone(ServiceTime.SOFIA));
		SpringApplication.run(LateMeterApplication.class, args);
	}

}
