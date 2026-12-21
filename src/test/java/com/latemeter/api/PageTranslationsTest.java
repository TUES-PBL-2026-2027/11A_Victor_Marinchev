package com.latemeter.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import com.latemeter.model.DayType;
import com.latemeter.model.VehicleType;
import com.latemeter.service.EstimateBasis;
import com.latemeter.service.EstimateStatus;

/**
 * The page translates every code the API returns, so a code without a translation would
 * show up as a raw key. i18n.js keeps one "key": "value" per line, which lets this test
 * read it without a JavaScript engine.
 */
class PageTranslationsTest {

	private static final Pattern DICTIONARY = Pattern.compile("(?ms)^\\t(\\w+): \\{\\n(.*?)^\\t\\},$");
	private static final Pattern ENTRY = Pattern.compile("^\\t\\t\"([^\"]+)\": \"((?:[^\"\\\\]|\\\\.)*)\",$");
	private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\w+)\\}");
	private static final Pattern HTML_KEY = Pattern.compile("data-i18n(?:-placeholder|-aria-label)?=\"([^\"]+)\"");
	private static final Pattern JS_STRING = Pattern.compile("\"([a-z]+(?:\\.[A-Za-z_]+)+)\"");

	/** The query parameters RequestParameters can name in INVALID_PARAMETER. */
	private static final List<String> QUERY_PARAMETERS = List.of("from", "to", "dayType", "mode", "query", "time");

	/** Errors the page makes itself: no answer at all, or an answer without a known code. */
	private static final List<String> PAGE_ERRORS = List.of("NETWORK", "UNEXPECTED");

	private static Map<String, Map<String, String>> dictionaries;

	@BeforeAll
	static void readDictionaries() throws IOException {
		dictionaries = parse(read("static/i18n.js"));
	}

	@Test
	void hasBulgarianAndEnglish() {
		assertEquals(Set.of("bg", "en"), dictionaries.keySet());
	}

	@Test
	void bothDictionariesHaveTheSameKeys() {
		Set<String> onlyBulgarian = difference(keys("bg"), keys("en"));
		Set<String> onlyEnglish = difference(keys("en"), keys("bg"));
		assertTrue(onlyBulgarian.isEmpty() && onlyEnglish.isEmpty(),
				"Only in bg: " + onlyBulgarian + "; only in en: " + onlyEnglish);
	}

	@Test
	void bothTranslationsOfAKeyHaveTheSamePlaceholders() {
		// A key missing from one language is reported by bothDictionariesHaveTheSameKeys.
		Set<String> common = keys("bg");
		common.retainAll(keys("en"));
		for (String key : common) {
			assertEquals(placeholders(dictionaries.get("bg").get(key)), placeholders(dictionaries.get("en").get(key)),
					key);
		}
	}

	@Test
	void noTranslationIsEmpty() {
		dictionaries.forEach((language, entries) -> entries.forEach((key, value) ->
				assertFalse(value.isBlank(), language + ": " + key)));
	}

	@Test
	void everyCodeFromTheApiHasATranslation() {
		List<String> required = new ArrayList<>();
		required.addAll(prefixed("error.", ErrorCode.values()));
		required.addAll(prefixed("status.", EstimateStatus.values()));
		required.addAll(prefixed("basis.", EstimateBasis.values()));
		required.addAll(prefixed("vehicle.", VehicleType.values()));
		required.addAll(prefixed("dayType.", DayType.values()));
		required.addAll(prefixed("mode.", EstimateMode.values()));
		PAGE_ERRORS.forEach(code -> required.add("error." + code));
		QUERY_PARAMETERS.forEach(name -> required.add("parameter." + name));
		for (String language : dictionaries.keySet()) {
			Set<String> missing = difference(new TreeSet<>(required), keys(language));
			assertTrue(missing.isEmpty(), language + " is missing " + missing);
		}
	}

	@Test
	void everyKeyThePageUsesExists() throws IOException {
		// Only dotted keys: "loading" would give the empty prefix and turn every dotted string
		// (e.g. the localStorage name "latemeter.mapBackground") into a key.
		Set<String> prefixes = keys("bg").stream().filter(key -> key.contains("."))
				.map(key -> key.substring(0, key.indexOf('.') + 1))
				.collect(Collectors.toSet());
		Set<String> used = new TreeSet<>(matches(HTML_KEY, read("static/index.html")));
		// Plain string literals in app.js that look like keys; keys built at run time are
		// covered by the codes above.
		matches(JS_STRING, read("static/app.js")).stream()
				.filter(literal -> prefixes.stream().anyMatch(literal::startsWith))
				.forEach(used::add);
		assertFalse(used.isEmpty());
		Set<String> missing = difference(used, keys("bg"));
		assertTrue(missing.isEmpty(), "Used by the page but not translated: " + missing);
	}

	/** The page is static and cannot read the configuration, so the number is written in it. */
	@Test
	void cautiousModeShowsTheConfiguredPercentile() throws IOException {
		List<PropertySource<?>> sources = new YamlPropertySourceLoader().load("application.yml",
				new ClassPathResource("application.yml"));
		Object percentile = sources.getFirst().getProperty("latemeter.analysis.percentile");
		assertNotNull(percentile);
		for (String language : dictionaries.keySet()) {
			for (String key : List.of("mode.PERCENTILE", "mode.hint", "history.line.PERCENTILE")) {
				String text = dictionaries.get(language).get(key);
				assertTrue(text.contains(percentile + "%"),
						language + " " + key + " should say " + percentile + "%: " + text);
			}
		}
	}

	@Test
	void parserRejectsALineItCannotRead() {
		String broken = "const TRANSLATIONS = {\n\tbg: {\n\t\t\"a.b\": \"x\",\n\t\t'c.d': \"y\",\n\t},\n};\n";
		assertThrows(AssertionError.class, () -> parse(broken));
	}

	@Test
	void parserRejectsADuplicateKey() {
		String duplicate = "const TRANSLATIONS = {\n\tbg: {\n\t\t\"a.b\": \"x\",\n\t\t\"a.b\": \"y\",\n\t},\n};\n";
		assertThrows(AssertionError.class, () -> parse(duplicate));
	}

	/** Fails on any line it cannot read, so that no key is skipped silently. Also used by HeatMapLegendTest. */
	static Map<String, Map<String, String>> parse(String script) {
		Map<String, Map<String, String>> result = new LinkedHashMap<>();
		Matcher dictionary = DICTIONARY.matcher(script);
		while (dictionary.find()) {
			Map<String, String> entries = new LinkedHashMap<>();
			for (String line : dictionary.group(2).split("\n")) {
				if (line.isBlank()) {
					continue;
				}
				Matcher entry = ENTRY.matcher(line);
				assertTrue(entry.matches(), "Cannot read this line of i18n.js: " + line);
				// JavaScript would silently keep the last of two equal keys.
				assertTrue(entries.put(entry.group(1), entry.group(2)) == null,
						"Duplicate key in " + dictionary.group(1) + ": " + entry.group(1));
			}
			result.put(dictionary.group(1), entries);
		}
		assertFalse(result.isEmpty(), "No dictionary found in i18n.js");
		return result;
	}

	static String read(String path) throws IOException {
		try (InputStream in = PageTranslationsTest.class.getClassLoader().getResourceAsStream(path)) {
			assertNotNull(in, path);
			// Git on Windows may check the files out with CRLF.
			return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
		}
	}

	private static Set<String> keys(String language) {
		return new TreeSet<>(dictionaries.get(language).keySet());
	}

	private static Set<String> difference(Set<String> a, Set<String> b) {
		Set<String> result = new TreeSet<>(a);
		result.removeAll(b);
		return result;
	}

	private static Set<String> placeholders(String text) {
		return matches(PLACEHOLDER, text);
	}

	private static Set<String> matches(Pattern pattern, String text) {
		Set<String> result = new TreeSet<>();
		Matcher matcher = pattern.matcher(text);
		while (matcher.find()) {
			result.add(matcher.group(1));
		}
		return result;
	}

	private static List<String> prefixed(String prefix, Enum<?>[] values) {
		return Arrays.stream(values).map(value -> prefix + value.name()).toList();
	}
}
