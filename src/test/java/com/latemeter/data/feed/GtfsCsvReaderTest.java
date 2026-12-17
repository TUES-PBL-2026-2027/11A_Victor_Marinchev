package com.latemeter.data.feed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class GtfsCsvReaderTest {

	@Test
	void quotedFieldMayContainCommasQuotesAndLineBreaks() throws IOException {
		GtfsCsvReader reader = reader("id,name,type\n1,\"a, \"\"b\"\"\nc\",3\n2,d,4\n");

		assertTrue(reader.next());
		assertEquals("a, \"b\"\nc", reader.required("name"));
		assertEquals("3", reader.required("type"));
		assertTrue(reader.next());
		assertEquals("2", reader.required("id"));
		assertFalse(reader.next());
	}

	@Test
	void byteOrderMarkWindowsLineEndsAndBlankLinesAreIgnored() throws IOException {
		GtfsCsvReader reader = reader("﻿id,name\r\n\r\n1,a\r\n\r\n");

		assertTrue(reader.next());
		assertEquals("1", reader.required("id"));
		assertEquals("a", reader.required("name"));
		assertFalse(reader.next());
	}

	@Test
	void lastRowMayHaveNoLineEnd() throws IOException {
		GtfsCsvReader reader = reader("id,name\n1,a");

		assertTrue(reader.next());
		assertEquals("a", reader.required("name"));
		assertFalse(reader.next());
	}

	@Test
	void missingValueIsNullWhenOptionalAndRejectedWhenRequired() throws IOException {
		GtfsCsvReader reader = reader("id,name\n1,\n2\n");

		reader.next();
		assertNull(reader.optional("name"));
		assertNull(reader.optional("no_such_column"));
		assertThrows(InvalidScheduleException.class, () -> reader.required("name"));
		reader.next();
		assertNull(reader.optional("name"));
	}

	@Test
	void unclosedQuoteIsRejected() throws IOException {
		GtfsCsvReader reader = reader("id,name\n1,\"a\n");

		assertThrows(InvalidScheduleException.class, reader::next);
	}

	@Test
	void emptyFileIsRejected() {
		assertThrows(InvalidScheduleException.class, () -> reader(""));
	}

	private static GtfsCsvReader reader(String text) throws IOException {
		return new GtfsCsvReader(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
	}
}
