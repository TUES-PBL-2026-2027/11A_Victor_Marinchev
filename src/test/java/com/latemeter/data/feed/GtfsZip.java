package com.latemeter.data.feed;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.springframework.core.io.FileSystemResource;

/**
 * The small timetable from src/test/resources, which a test can edit before use.
 * Its weekday service starts on Thursday, 17 Dec 2026.
 */
public final class GtfsZip {

	private final Map<String, String> files = new LinkedHashMap<>();

	public static GtfsZip small() {
		GtfsZip zip = new GtfsZip();
		try (InputStream resource = GtfsZip.class.getResourceAsStream("/gtfs/small-gtfs.zip");
				ZipInputStream in = new ZipInputStream(resource)) {
			for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
				zip.files.put(entry.getName(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
			}
			return zip;
		}
		catch (IOException e) {
			throw new IllegalStateException("Cannot read the test timetable", e);
		}
	}

	public GtfsZip replace(String fileName, String text, String replacement) {
		String content = files.get(fileName);
		if (!content.contains(text)) {
			throw new IllegalArgumentException(fileName + " does not contain: " + text);
		}
		files.put(fileName, content.replace(text, replacement));
		return this;
	}

	public GtfsZip withFile(String fileName, String content) {
		files.put(fileName, content);
		return this;
	}

	public GtfsZip withoutFile(String fileName) {
		files.remove(fileName);
		return this;
	}

	public Path writeTo(Path target) {
		try (OutputStream file = Files.newOutputStream(target); ZipOutputStream out = new ZipOutputStream(file)) {
			for (Map.Entry<String, String> entry : files.entrySet()) {
				out.putNextEntry(new ZipEntry(entry.getKey()));
				out.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
			}
			return target;
		}
		catch (IOException e) {
			throw new IllegalStateException("Cannot write " + target, e);
		}
	}

	public static ScheduleSource sourceOf(Path zip) {
		return new GtfsZipScheduleSource(new FileSystemResource(zip));
	}
}
