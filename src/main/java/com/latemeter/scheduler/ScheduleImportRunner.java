package com.latemeter.scheduler;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.latemeter.service.ImportReport;
import com.latemeter.service.ScheduleImportService;

/** Starts the timetable import when the application starts and then once a day. */
@Component
public class ScheduleImportRunner implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(ScheduleImportRunner.class);

	private static final int MAX_TRIPS_IN_WARNING = 5;

	private final ScheduleImportService importService;

	public ScheduleImportRunner(ScheduleImportService importService) {
		this.importService = importService;
	}

	@Override
	public void run(ApplicationArguments args) {
		importSchedule();
	}

	@Scheduled(cron = "${latemeter.schedule.import-cron}")
	public void importSchedule() {
		log.info("Timetable import started");
		try {
			logReport(importService.importSchedule());
		}
		catch (RuntimeException e) {
			// The application keeps working with the timetable from the last successful import.
			log.error("Timetable import failed, nothing was changed", e);
		}
	}

	private static void logReport(ImportReport report) {
		log.info("Timetable import finished: {} lines, {} trips, {} stops, {} stop times; {} trips deactivated",
				report.lines(), report.trips(), report.stops(), report.stopTimes(), report.deactivatedTrips());
		if (!report.missingLines().isEmpty()) {
			log.warn("Tracked lines without trips in the timetable: {}", report.missingLines());
		}
		warnAboutTrips("with a changed time", report.tripsWithChangedTimes());
		warnAboutTrips("without one of their stops", report.tripsWithMissingStops());
	}

	private static void warnAboutTrips(String problem, List<String> gtfsTripIds) {
		if (!gtfsTripIds.isEmpty()) {
			log.warn("{} known trips came {}; the delays of their old observations may be affected, e.g. {}",
					gtfsTripIds.size(), problem, gtfsTripIds.stream().limit(MAX_TRIPS_IN_WARNING).toList());
		}
	}
}
