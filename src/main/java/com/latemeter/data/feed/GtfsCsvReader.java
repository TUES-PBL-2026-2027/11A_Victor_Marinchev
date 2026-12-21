package com.latemeter.data.feed;

import java.io.BufferedReader;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads a GTFS file row by row, so that the size of the file does not matter.
 * Splitting lines by comma is not enough: a quoted field may contain commas,
 * quotes and line breaks.
 */
final class GtfsCsvReader implements Closeable {

	private static final int END_OF_FILE = -1;
	private static final char BYTE_ORDER_MARK = '﻿';

	private final BufferedReader reader;
	private final Map<String, Integer> columns = new HashMap<>();
	private final List<String> header;
	private List<String> row;

	GtfsCsvReader(InputStream in) throws IOException {
		reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
		skipByteOrderMark();
		if (!next()) {
			throw new InvalidScheduleException("the file is empty");
		}
		header = List.copyOf(row);
		for (int i = 0; i < row.size(); i++) {
			columns.put(row.get(i).strip(), i);
		}
	}

	/** The column names as written in the file. */
	List<String> header() {
		return header;
	}

	/** All fields of the current row, unquoted. */
	List<String> fields() {
		return List.copyOf(row);
	}

	/** @return false at the end of the file */
	boolean next() throws IOException {
		do {
			row = readRow();
		}
		while (row != null && isBlankLine(row));
		return row != null;
	}

	String required(String column) {
		String value = optional(column);
		if (value == null) {
			throw new InvalidScheduleException("a row has no " + column + ": " + row);
		}
		return value;
	}

	/** @return null if the column or the value is missing */
	String optional(String column) {
		Integer index = columns.get(column);
		if (index == null || index >= row.size() || row.get(index).isBlank()) {
			return null;
		}
		return row.get(index).strip();
	}

	@Override
	public void close() throws IOException {
		reader.close();
	}

	private void skipByteOrderMark() throws IOException {
		reader.mark(1);
		if (reader.read() != BYTE_ORDER_MARK) {
			reader.reset();
		}
	}

	private static boolean isBlankLine(List<String> fields) {
		return fields.size() == 1 && fields.get(0).isBlank();
	}

	private List<String> readRow() throws IOException {
		int c = reader.read();
		if (c == END_OF_FILE) {
			return null;
		}
		List<String> fields = new ArrayList<>();
		StringBuilder field = new StringBuilder();
		while (c != '\n' && c != END_OF_FILE) {
			if (c == '"') {
				readQuoted(field);
			}
			else if (c == ',') {
				fields.add(field.toString());
				field.setLength(0);
			}
			else if (c != '\r') {
				field.append((char) c);
			}
			c = reader.read();
		}
		fields.add(field.toString());
		return fields;
	}

	private void readQuoted(StringBuilder field) throws IOException {
		while (true) {
			int c = reader.read();
			if (c == END_OF_FILE) {
				throw new InvalidScheduleException("the file ends inside a quoted field");
			}
			if (c == '"' && !skipSecondQuote()) {
				return;
			}
			field.append((char) c);
		}
	}

	/** Inside a quoted field, "" means one quote character and not the end of the field. */
	private boolean skipSecondQuote() throws IOException {
		reader.mark(1);
		if (reader.read() == '"') {
			return true;
		}
		reader.reset();
		return false;
	}
}
