package com.latemeter.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The colour limits of the heat map live in app.js, the words for them in i18n.js and the
 * legend in index.html: the legend must say what the map draws.
 */
class HeatMapLegendTest {

	private static final Pattern STEP = Pattern.compile(
			"\\{ upTo: (-?\\d+|Infinity), color: \"--(heat-[a-z-]+)\", weight: \\d+, label: \"([^\"]+)\" \\}");
	private static final Pattern NO_DATA = Pattern.compile(
			"HEAT_NO_DATA = \\{ color: \"--(heat-[a-z-]+)\"[^}]*label: \"([^\"]+)\" \\}");
	private static final Pattern LEGEND = Pattern.compile(
			"heat-swatch (heat-[a-z-]+)\"></span><span data-i18n=\"([^\"]+)\"");

	/** One colour step of app.js; upTo is null for Infinity. */
	private record Step(Integer upTo, String className, String label) {
	}

	private static List<Step> steps;
	private static Step noData;
	private static String page;
	private static String styles;
	private static Map<String, Map<String, String>> dictionaries;

	@BeforeAll
	static void read() throws IOException {
		String script = PageTranslationsTest.read("static/app.js");
		steps = new ArrayList<>();
		Matcher step = STEP.matcher(script);
		while (step.find()) {
			steps.add(new Step(step.group(1).equals("Infinity") ? null : Integer.valueOf(step.group(1)),
					step.group(2), step.group(3)));
		}
		Matcher none = NO_DATA.matcher(script);
		assertTrue(none.find(), "HEAT_NO_DATA not found in app.js");
		noData = new Step(null, none.group(1), none.group(2));
		page = PageTranslationsTest.read("static/index.html");
		styles = PageTranslationsTest.read("static/styles.css");
		dictionaries = PageTranslationsTest.parse(PageTranslationsTest.read("static/i18n.js"));
	}

	/** Whole seconds, as the API sends them: blue under −30, green up to 15, then 45 and 90 (DECISIONS.md). */
	@Test
	void theLimitsAreTheAgreedOnes() {
		assertEquals(Arrays.asList(-31, 15, 45, 90, null), steps.stream().map(Step::upTo).toList());
		assertEquals(List.of("heat-catch-up", "heat-on-time", "heat-low", "heat-medium", "heat-high"),
				steps.stream().map(Step::className).toList());
	}

	@Test
	void theLegendListsEveryStepInOrderThenTooLittleData() {
		List<String> expected = new ArrayList<>();
		steps.forEach(s -> expected.add(s.className() + " " + s.label()));
		expected.add(noData.className() + " " + noData.label());

		List<String> legend = new ArrayList<>();
		Matcher item = LEGEND.matcher(page);
		while (item.find()) {
			legend.add(item.group(1) + " " + item.group(2));
		}
		assertEquals(expected, legend);
	}

	@Test
	void everyStepHasItsColourInTheStyles() {
		List<Step> all = new ArrayList<>(steps);
		all.add(noData);
		for (Step s : all) {
			assertTrue(styles.contains("--" + s.className() + ":"), "no colour --" + s.className());
			assertTrue(styles.contains("." + s.className() + " {"), "no legend class ." + s.className());
		}
	}

	/**
	 * The first step says "under" the next limit and the last one "over" its own; the others
	 * name both ends, so the limit between two steps appears in the words of both.
	 */
	@Test
	void bothLanguagesNameTheLimitsTheMapUses() {
		int last = steps.size() - 1;
		for (String language : dictionaries.keySet()) {
			Map<String, String> texts = dictionaries.get(language);
			for (int i = 0; i < last; i++) {
				int limit = steps.get(i).upTo();
				String below = texts.get(steps.get(i).label());
				String above = texts.get(steps.get(i + 1).label());
				String belowEnd = minutes(i == 0 ? limit + 1 : limit);
				String aboveStart = minutes(i + 1 == last ? limit : limit + 1);
				assertTrue(below.contains(belowEnd), language + " " + steps.get(i).label() + " should say " + belowEnd + ": " + below);
				assertTrue(above.contains(aboveStart),
						language + " " + steps.get(i + 1).label() + " should say " + aboveStart + ": " + above);
			}
		}
	}

	/** As the page writes a delay: 90 -> "+1:30", -30 -> "−0:30" (a real minus sign). */
	private static String minutes(int seconds) {
		int value = Math.abs(seconds);
		return (seconds < 0 ? "−" : "+") + value / 60 + ":" + String.format("%02d", value % 60);
	}
}
