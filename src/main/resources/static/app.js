"use strict";

// Data from the API is put on the page only with textContent (directly or through el()),
// never with innerHTML: stop names and headsigns come from an outside source.
(() => {
	const { t } = I18n;

	const VIEWS = ["line", "stop", "ranking", "map"];
	const HOURS = 24;
	const SEARCH_DELAY_MS = 300;
	// The colour follows the day type, not its position in the answer.
	const DAY_TYPE_COLORS = { WEEKDAY: "--series-1", WEEKEND: "--series-2" };
	// The added delay of a segment in whole seconds, as the API sends it (limits: DECISIONS.md).
	// The width grows with the time lost, so its order can be read without colour too; blue and
	// green differ clearly in hue, also for colour blindness. The legend in index.html matches.
	const HEAT_STEPS = [
		{ upTo: -31, color: "--heat-catch-up", weight: 4, label: "map.bin.catchUp" },
		{ upTo: 15, color: "--heat-on-time", weight: 4, label: "map.bin.onTime" },
		{ upTo: 45, color: "--heat-low", weight: 5, label: "map.bin.low" },
		{ upTo: 90, color: "--heat-medium", weight: 6, label: "map.bin.medium" },
		{ upTo: Infinity, color: "--heat-high", weight: 7, label: "map.bin.high" },
	];
	const HEAT_NO_DATA = { color: "--heat-none", weight: 3, dashArray: "6 6", label: "map.bin.none" };
	const SOFIA_CENTER = [42.6977, 23.3219];
	const OSM_TILES = "https://tile.openstreetmap.org/{z}/{x}/{y}.png";
	// Grey by default: the red and orange roads of the tiles look like delays.
	const MAP_BACKGROUNDS = ["grey", "colour"];
	const MAP_BACKGROUND_KEY = "latemeter.mapBackground";

	const state = {
		tab: "line",
		lines: [],
		statistics: null,
		timetable: null,
		ranking: null,
		stop: null,
		stopResults: null,
		// The line filter of the timetable, "TRAM-20" as in the address; null shows all lines.
		stopLine: null,
		// The line → direction → stop picker: { key, data (the directions answer), direction }.
		route: null,
		// The trip opened under its row: { key, line, scheduled, headsign }; its days and a failed request.
		trip: null,
		history: null,
		historyError: null,
		// Until the passenger chooses, the API decides (the type of today's timetable) and the page shows its answer.
		dayTypeChosen: false,
		segments: null,
		mapDirection: 0,
		mapHour: new Date().getHours(),
		mapDayTypeChosen: false,
		// The map moves to the route only when the route changes, not when the hour does.
		mapFit: true,
		loaded: { line: false, stop: false, ranking: false, map: false },
		// view -> { text: () => string, isError }; a function, so that it follows the language.
		messages: {},
	};
	const charts = {};
	const controllers = {};
	let searchTimer;
	// Created the first time the map tab is shown: Leaflet needs a visible box to measure.
	let leafletMap = null;
	let routeLayer = null;

	const $ = (id) => document.getElementById(id);

	// ---- Formatting ------------------------------------------------------------------

	/** 114 -> "+1:54", -45 -> "−0:45"; unsigned for the ranking, which has no sign. */
	function clock(seconds, signed = true) {
		const rounded = Math.round(seconds);
		const sign = !signed || rounded === 0 ? "" : rounded > 0 ? "+" : "−";
		const abs = Math.abs(rounded);
		return `${sign}${Math.floor(abs / 60)}:${String(abs % 60).padStart(2, "0")}`;
	}

	const formatDelay = (seconds) => t("unit.minutes", { value: clock(seconds) });
	const formatDeviation = (seconds) => t("unit.minutes", { value: clock(seconds, false) });
	const observations = (count) => t(count === 1 ? "observations.one" : "observations.other", { count });
	const tripsText = (count) => t(count === 1 ? "trips.one" : "trips.other", { count });
	const daysText = (count) => t(count === 1 ? "days.one" : "days.other", { count });

	/**
	 * "192 observations · 13 trips · 1 day": one late trip counts at every stop, so the trips
	 * and days say how much the observations are worth. The trips are left out when they are
	 * the observations, as on the map, where a trip gives one value per segment.
	 */
	function basisText(item) {
		const parts = [observations(item.observations)];
		if (item.observations > 0) {
			if (item.trips !== item.observations) {
				parts.push(tripsText(item.trips));
			}
			parts.push(daysText(item.days));
		}
		return parts.join(" · ");
	}
	const lineName = (line) => `${t(`vehicle.${line.type}`)} ${line.number}`;
	/** "TRAM-20": a line in the address and in the filter of the timetable. */
	const lineKey = (line) => `${line.type}-${line.number}`;
	const findLine = (key) => state.lines.find((line) => lineKey(line) === key);
	const sameStop = (a, b) => Boolean(a && b) && String(a.id) === String(b.id);
	const pad = (number) => String(number).padStart(2, "0");

	function estimateText(item, format) {
		const value = item.status === "OK" ? format(item.delaySeconds) : t(`status.${item.status}`);
		return `${value} (${basisText(item)})`;
	}

	// ---- DOM helpers -------------------------------------------------------------------

	function el(tag, props = {}, ...children) {
		const element = document.createElement(tag);
		if (props.className) {
			element.className = props.className;
		}
		if (props.text !== undefined) {
			element.textContent = props.text;
		}
		for (const [name, value] of Object.entries(props.attrs ?? {})) {
			element.setAttribute(name, value);
		}
		element.append(...children);
		return element;
	}

	/** A cell is a string, { text, className, children } or a ready element. */
	function cell(tag, value) {
		if (value instanceof Node) {
			return el(tag, {}, value);
		}
		return typeof value === "string"
			? el(tag, { text: value })
			: el(tag, { text: value.text, className: value.className }, ...(value.children ?? []));
	}

	function tableHead(headers) {
		return el("thead", {}, el("tr", {}, ...headers.map((header) => {
			const th = cell("th", header);
			th.scope = "col";
			return th;
		})));
	}

	function fillTable(table, headers, rows) {
		table.replaceChildren(tableHead(headers),
			el("tbody", {}, ...rows.map((cells) => el("tr", {}, ...cells.map((value) => cell("td", value))))));
	}

	/** "2026-12-21" as a local date, not UTC midnight, so the day never shifts. */
	function formatDate(iso, options) {
		const [year, month, day] = iso.split("-").map(Number);
		return new Intl.DateTimeFormat(I18n.language(), options).format(new Date(year, month - 1, day));
	}

	const shortDate = (iso) => formatDate(iso, { day: "numeric", month: "short" });
	const longDate = (iso) => formatDate(iso, { weekday: "short", day: "numeric", month: "long", year: "numeric" });

	const cssVar = (name) => getComputedStyle(document.documentElement).getPropertyValue(name).trim();

	// ---- Messages ----------------------------------------------------------------------

	function showMessage(view, text, isError = false) {
		state.messages[view] = { text, isError };
		renderMessage(view);
	}

	function clearMessage(view) {
		delete state.messages[view];
		renderMessage(view);
	}

	function renderMessage(view) {
		const element = $(`${view}-message`);
		const message = state.messages[view];
		element.hidden = !message;
		element.textContent = message ? message.text() : "";
		element.classList.toggle("error", Boolean(message?.isError));
	}

	// ---- API ---------------------------------------------------------------------------

	class RequestError extends Error {
		constructor(code, parameter) {
			super(code);
			this.code = code;
			this.parameter = parameter;
		}
	}

	/** Blank parameters are left out: the API then uses its defaults. */
	async function getJson(path, params = {}, signal = undefined) {
		const query = new URLSearchParams();
		for (const [name, value] of Object.entries(params)) {
			if (value) {
				query.set(name, value);
			}
		}
		const url = query.toString() ? `${path}?${query}` : path;
		let response;
		try {
			response = await fetch(url, { signal, headers: { Accept: "application/json" } });
		}
		catch (error) {
			if (error.name === "AbortError") {
				throw error;
			}
			throw new RequestError("NETWORK");
		}
		if (response.ok) {
			return response.json();
		}
		const body = await response.json().catch(() => null);
		const known = typeof body?.code === "string" && I18n.has(`error.${body.code}`);
		throw known ? new RequestError(body.code, body.parameter) : new RequestError("UNEXPECTED");
	}

	function errorText(error) {
		if (!(error instanceof RequestError)) {
			return t("error.UNEXPECTED");
		}
		const name = error.parameter;
		const parameter = name && I18n.has(`parameter.${name}`) ? t(`parameter.${name}`) : (name ?? "");
		return t(`error.${error.code}`, { parameter });
	}

	/** A newer request with the same name cancels the older one, so a late answer never wins. */
	function newSignal(name) {
		controllers[name]?.abort();
		controllers[name] = new AbortController();
		return controllers[name].signal;
	}

	/** The previous result stays visible, dimmed, until the new one arrives. */
	function setBusy(view, busy) {
		const result = $(`${view}-result`);
		result.classList.toggle("busy", busy);
		if (busy && result.hidden) {
			showMessage(view, () => t("loading"));
		}
	}

	async function load(view, path, params, onData) {
		const signal = newSignal(view);
		setBusy(view, true);
		try {
			const data = await getJson(path, params, signal);
			clearMessage(view);
			onData(data);
		}
		catch (error) {
			if (error.name === "AbortError") {
				return;
			}
			if (!(error instanceof RequestError)) {
				console.error(error);
			}
			onData(null);
			showError(view, error);
		}
		finally {
			if (!signal.aborted) {
				setBusy(view, false);
			}
		}
	}

	function showError(view, error) {
		showMessage(view, () => errorText(error), true);
	}

	// ---- Period (shared by the three views) ----------------------------------------

	function periodParams() {
		return { from: $("period-from").value, to: $("period-to").value };
	}

	/** Shows the period the API used, also when it came from its defaults. */
	function showPeriod(data) {
		$("period-from").value = data.from;
		$("period-to").value = data.to;
	}

	function onPeriodChange() {
		VIEWS.forEach((view) => {
			state.loaded[view] = view === state.tab;
		});
		loadView(state.tab);
	}

	// ---- Charts ------------------------------------------------------------------------

	function applyChartTheme() {
		Chart.defaults.font.family = getComputedStyle(document.body).fontFamily;
		Chart.defaults.color = cssVar("--text-secondary");
		Chart.defaults.borderColor = cssVar("--grid");
	}

	function destroyChart(name) {
		charts[name]?.destroy();
		delete charts[name];
	}

	/**
	 * Chart.js leaves points without a value out of its tooltip, so an hour with too few
	 * observations would show nothing. This plugin picks the hour under the pointer and
	 * shades it; the page shows its own tooltip for both day types.
	 */
	function hourHoverPlugin(onHour) {
		return {
			id: "hourHover",
			afterEvent(chart, args) {
				const event = args.event;
				let hour = null;
				if (event.type !== "mouseout" && args.inChartArea) {
					hour = Math.min(HOURS - 1, Math.max(0, Math.round(chart.scales.x.getValueForPixel(event.x))));
				}
				if (hour !== chart.$hour) {
					chart.$hour = hour;
					args.changed = true;
					onHour(chart, hour);
				}
			},
			beforeDatasetsDraw(chart) {
				if (chart.$hour === null || chart.$hour === undefined) {
					return;
				}
				const x = chart.scales.x;
				const width = x.getPixelForValue(1) - x.getPixelForValue(0);
				const { top, bottom } = chart.chartArea;
				chart.ctx.save();
				chart.ctx.fillStyle = cssVar("--hover-band");
				chart.ctx.fillRect(x.getPixelForValue(chart.$hour) - width / 2, top, width, bottom - top);
				chart.ctx.restore();
			},
		};
	}

	function minutesAxis(title) {
		return {
			beginAtZero: true,
			title: { display: true, text: title },
			ticks: { callback: (minutes) => clock(minutes * 60) },
			// The zero line (on time) is drawn like an axis, the rest as a light grid.
			grid: { color: (context) => (context.tick?.value === 0 ? cssVar("--axis") : cssVar("--grid")) },
			border: { display: false },
		};
	}

	// ---- Use case 2: a line by hour ----------------------------------------------------

	function renderLineOptions() {
		for (const select of [$("line-select"), $("map-line-select")]) {
			const selected = select.value;
			select.replaceChildren(...state.lines.map((line, index) =>
				el("option", { text: lineName(line), attrs: { value: String(index) } })));
			if (selected) {
				select.value = selected;
			}
		}
	}

	function loadStatistics() {
		const line = state.lines[Number($("line-select").value)];
		if (!line) {
			return;
		}
		const path = `/api/lines/${encodeURIComponent(line.type)}/${encodeURIComponent(line.number)}/statistics`;
		load("line", path, periodParams(), (data) => {
			state.statistics = data;
			if (data) {
				showPeriod(data);
				const anyEstimate = data.dayTypes.some((day) => day.hours.some((hour) => hour.status === "OK"));
				if (!anyEstimate) {
					showMessage("line", () => t("line.noData"));
				}
			}
			renderStatistics();
		});
	}

	function renderStatistics() {
		const data = state.statistics;
		$("line-result").hidden = !data;
		$("line-tooltip").hidden = true;
		destroyChart("line");
		if (!data) {
			return;
		}
		applyChartTheme();
		const surface = cssVar("--surface");
		charts.line = new Chart($("line-chart"), {
			type: "line",
			data: {
				labels: Array.from({ length: HOURS }, (_, hour) => String(hour)),
				datasets: data.dayTypes.map((day) => {
					const color = cssVar(DAY_TYPE_COLORS[day.dayType]);
					return {
						label: t(`dayType.${day.dayType}`),
						// null, not 0: Chart.js leaves a gap, as the hour has no estimate.
						data: day.hours.map((hour) => (hour.status === "OK" ? hour.delaySeconds / 60 : null)),
						spanGaps: false,
						borderColor: color,
						backgroundColor: color,
						borderWidth: 2,
						pointRadius: 5,
						pointHoverRadius: 6,
						pointBorderColor: surface,
						pointBorderWidth: 2,
					};
				}),
			},
			options: {
				responsive: true,
				maintainAspectRatio: false,
				animation: false,
				plugins: {
					legend: { labels: { usePointStyle: true, pointStyle: "circle" } },
					tooltip: { enabled: false },
				},
				scales: {
					x: {
						title: { display: true, text: t("chart.scheduledHour") },
						grid: { display: false },
						border: { color: cssVar("--axis") },
					},
					y: minutesAxis(t("chart.delayMinutes")),
				},
			},
			plugins: [hourHoverPlugin(showHourTooltip)],
		});
		fillTable($("line-table"),
			[t("table.hour"), ...data.dayTypes.map((day) => t(`dayType.${day.dayType}`))],
			Array.from({ length: HOURS }, (_, hour) => [
				`${pad(hour)}:00`,
				...data.dayTypes.map((day) => estimateText(day.hours[hour], formatDelay)),
			]));
	}

	function showHourTooltip(chart, hour) {
		const tooltip = $("line-tooltip");
		if (hour === null || !state.statistics) {
			tooltip.hidden = true;
			return;
		}
		tooltip.replaceChildren(
			el("div", { className: "tooltip-title", text: `${pad(hour)}:00–${pad(hour)}:59` }),
			...state.statistics.dayTypes.map((day) => {
				const swatch = el("span", { className: "swatch" });
				swatch.style.background = cssVar(DAY_TYPE_COLORS[day.dayType]);
				return el("div", { className: "tooltip-row" }, swatch,
					el("span", { text: `${t(`dayType.${day.dayType}`)}: ${estimateText(day.hours[hour], formatDelay)}` }));
			}));
		tooltip.hidden = false;
		// Beside the hour, on the side where it fits.
		const x = chart.scales.x.getPixelForValue(hour);
		const boxWidth = chart.canvas.parentElement.clientWidth;
		let left = x + 14;
		if (left + tooltip.offsetWidth > boxWidth) {
			left = Math.max(0, x - 14 - tooltip.offsetWidth);
		}
		tooltip.style.left = `${left}px`;
		tooltip.style.top = `${chart.chartArea.top}px`;
	}

	// ---- Use case 3: realistic timetable ------------------------------------------------

	function onSearchInput() {
		clearTimeout(searchTimer);
		const query = $("stop-query").value.trim();
		if (!query) {
			newSignal("search");
			state.stopResults = null;
			renderStopResults();
			return;
		}
		searchTimer = setTimeout(() => searchStops(query), SEARCH_DELAY_MS);
	}

	async function searchStops(query) {
		const signal = newSignal("search");
		showMessage("stop", () => t("stop.searching"));
		try {
			state.stopResults = await getJson("/api/stops", { query }, signal);
			if (state.stopResults.length) {
				clearMessage("stop");
			}
			else {
				showMessage("stop", () => t("stop.noResults"));
			}
		}
		catch (error) {
			if (error.name === "AbortError") {
				return;
			}
			state.stopResults = null;
			showError("stop", error);
		}
		renderStopResults();
	}

	function renderStopResults() {
		const list = $("stop-results");
		const results = state.stopResults ?? [];
		list.hidden = results.length === 0;
		list.replaceChildren(...results.map((stop) => {
			const button = el("button", { attrs: { type: "button" } },
				el("span", { className: "stop-code", text: stop.code ?? "" }),
				el("span", { text: stop.name }));
			button.addEventListener("click", () => chooseStop(stop));
			return el("li", {}, button);
		}));
	}

	/** From the search: a new stop shows all its lines. */
	function chooseStop(stop) {
		openStop(stop, null);
	}

	/**
	 * The one way to a stop's timetable: from the search, the route picker, the map and the
	 * address. Choosing by line sets the filter on that line.
	 *
	 * @param line    "TRAM-20" or null for all lines
	 * @param dayType from the map, so that both show the same day type; null keeps the choice
	 */
	function openStop(stop, line, dayType = null) {
		if (!sameStop(stop, state.stop)) {
			closeTrip();
		}
		state.stop = stop;
		state.stopLine = line;
		if (dayType) {
			state.dayTypeChosen = true;
			$("stop-day-type").value = dayType;
		}
		state.stopResults = null;
		$("stop-query").value = stop.name ?? "";
		renderStopResults();
		if (!line) {
			state.route = null;
			renderRoutePicker();
		}
		if (state.tab === "stop") {
			writeHash();
			loadTimetable();
		}
		else {
			state.loaded.stop = false;
			showTab("stop");
		}
	}

	function selectedMode() {
		return document.querySelector("input[name=stop-mode]:checked").value;
	}

	function loadTimetable() {
		if (!state.stop) {
			showMessage("stop", () => t("stop.prompt"));
			return;
		}
		const params = {
			...periodParams(),
			dayType: state.dayTypeChosen ? $("stop-day-type").value : "",
			mode: selectedMode().toLowerCase(),
		};
		load("stop", `/api/stops/${encodeURIComponent(state.stop.id)}/timetable`, params, (data) => {
			state.timetable = data;
			if (data) {
				// From the address only the id is known; the name comes with the answer.
				state.stop = data.stop;
				$("stop-query").value = data.stop.name;
				// A line that does not stop here (an old link) shows all lines.
				if (state.stopLine && !linesAt(data).some((line) => lineKey(line) === state.stopLine)) {
					state.stopLine = null;
					state.route = null;
				}
				writeHash();
				showPeriod(data);
				$("stop-day-type").value = data.dayType;
				document.querySelectorAll("input[name=stop-mode]").forEach((radio) => {
					radio.checked = radio.value === data.mode;
				});
				if (data.arrivals.length === 0) {
					showMessage("stop", () => t("stop.noTrips"));
				}
			}
			// An open trip stays open if the new timetable still shows it; its days follow the new choices.
			const keepTrip = data && state.trip && shownArrivals(data).some((arrival) => tripKey(arrival) === state.trip.key);
			if (keepTrip) {
				state.history = null;
				state.historyError = null;
				loadHistory();
			}
			else {
				closeTrip();
			}
			renderTimetable();
			if (data) {
				syncRoutePicker(data);
			}
		});
	}

	/** The lines at the stop, in the order of the line list (application.yml). */
	function linesAt(data) {
		const order = (line) => {
			const index = state.lines.findIndex((known) => lineKey(known) === lineKey(line));
			return index < 0 ? state.lines.length : index;
		};
		const unique = new Map(data.arrivals.map((arrival) => [lineKey(arrival.line), arrival.line]));
		return [...unique.values()].sort((a, b) => order(a) - order(b));
	}

	const shownArrivals = (data) => (state.stopLine
		? data.arrivals.filter((arrival) => lineKey(arrival.line) === state.stopLine)
		: data.arrivals);

	/** "All" and one button for each line; hidden at a stop of one line, where it changes nothing. */
	function renderLineFilter(data) {
		const lines = linesAt(data);
		const fieldset = $("stop-line-filter");
		fieldset.hidden = lines.length < 2;
		const option = (value, text) => {
			const radio = el("input", { attrs: { type: "radio", name: "stop-line", value } });
			radio.checked = value === (state.stopLine ?? "");
			radio.addEventListener("change", () => chooseLineFilter(value || null));
			return el("label", {}, radio, el("span", { text }));
		};
		fieldset.replaceChildren(el("legend", { text: t("line.label") }), option("", t("stop.allLines")),
			...lines.map((line) => option(lineKey(line), lineName(line))));
	}

	function chooseLineFilter(line) {
		state.stopLine = line;
		if (state.trip && line && lineKey(state.trip.line) !== line) {
			closeTrip();
		}
		writeHash();
		renderTimetable();
		if (line) {
			syncRoutePicker(state.timetable);
		}
		else {
			state.route = null;
			renderRoutePicker();
		}
		document.querySelector(`input[name=stop-line][value="${CSS.escape(line ?? "")}"]`)?.focus();
	}

	// ---- The second way to a stop: line → direction → stop ----------------------------------

	/** Placeholder first: choosing a line alone does not change the timetable. */
	function renderRouteLineOptions() {
		const select = $("route-line");
		select.replaceChildren(el("option", { text: t("stop.chooseLine"), attrs: { value: "" } }),
			...state.lines.map((line) => el("option", { text: lineName(line), attrs: { value: lineKey(line) } })));
		select.value = state.route?.key ?? "";
	}

	/** The day type of the timetable shown, so that the routes are the ones of its trips. */
	const routeDayType = () => (state.dayTypeChosen ? $("stop-day-type").value : (state.timetable?.dayType ?? ""));

	async function loadDirections(key) {
		const line = findLine(key);
		if (!line) {
			state.route = null;
			renderRoutePicker();
			return;
		}
		const signal = newSignal("directions");
		const path = `/api/lines/${encodeURIComponent(line.type)}/${encodeURIComponent(line.number)}/directions`;
		try {
			const data = await getJson(path, { dayType: routeDayType() }, signal);
			state.route = { key, data, direction: directionWithStop(data, state.route?.key === key ? state.route.direction : 0) };
			if (data.directions.length === 0) {
				showMessage("stop", () => t("map.noTrips"));
			}
		}
		catch (error) {
			if (error.name === "AbortError") {
				return;
			}
			state.route = null;
			showError("stop", error);
		}
		renderRoutePicker();
	}

	/** The direction given if it passes the stop shown (many stops are on both), else the first that does. */
	function directionWithStop(data, given) {
		const passes = (direction) => direction?.stops.some((stop) => sameStop(stop, state.stop));
		if (passes(data.directions[given])) {
			return given;
		}
		const index = data.directions.findIndex(passes);
		return index < 0 ? Math.min(given, Math.max(0, data.directions.length - 1)) : index;
	}

	/** After a timetable: the picker shows its line, direction and stop when chosen by line. */
	function syncRoutePicker(data) {
		const key = state.stopLine ?? state.route?.key;
		if (!key) {
			renderRoutePicker();
			return;
		}
		if (state.route?.key !== key || !state.route.data || state.route.data.dayType !== data.dayType) {
			state.route = { key, data: null, direction: state.route?.key === key ? state.route.direction : 0 };
			renderRoutePicker();
			loadDirections(key);
			return;
		}
		state.route.direction = directionWithStop(state.route.data, state.route.direction);
		renderRoutePicker();
	}

	function renderRoutePicker() {
		renderRouteLineOptions();
		const route = state.route;
		const directions = route?.data?.directions ?? [];
		const directionSelect = $("route-direction");
		directionSelect.replaceChildren(...directions.map((direction, index) => el("option", {
			text: t("map.directionOption", { from: direction.stops[0].name, to: direction.stops.at(-1).name,
				trips: direction.trips }),
			attrs: { value: String(index) },
		})));
		directionSelect.disabled = directions.length < 2;
		directionSelect.value = String(route?.direction ?? 0);

		const stops = directions[route?.direction ?? 0]?.stops ?? [];
		const stopSelect = $("route-stop");
		stopSelect.replaceChildren(el("option", { text: t("stop.chooseStop"), attrs: { value: "" } }),
			...stops.map((stop, index) => el("option", {
				text: `${index + 1}. ${stopLabel(stop)}`,
				attrs: { value: String(index) },
			})));
		stopSelect.disabled = stops.length === 0;
		// The stop shown, if it is on this direction and the timetable is filtered on this line.
		const shown = state.stopLine === route?.key ? stops.findIndex((stop) => sameStop(stop, state.stop)) : -1;
		stopSelect.value = shown < 0 ? "" : String(shown);
	}

	function onRouteStopChange() {
		const route = state.route;
		const stop = route?.data?.directions[route.direction]?.stops[Number($("route-stop").value)];
		if (stop && $("route-stop").value !== "") {
			openStop(stop, route.key);
		}
	}

	// ---- The choice in the address: #stop/204?line=TRAM-20 ----------------------------------

	/** The line, and the day type and mode only when chosen, so that a link shows what it showed. */
	function stopHash() {
		if (!state.stop) {
			return "#stop";
		}
		const query = new URLSearchParams();
		if (state.stopLine) {
			query.set("line", state.stopLine);
		}
		if (state.dayTypeChosen) {
			query.set("dayType", $("stop-day-type").value);
		}
		if (selectedMode() !== "MEDIAN") {
			query.set("mode", selectedMode());
		}
		const text = query.toString();
		return `#stop/${encodeURIComponent(state.stop.id)}${text ? `?${text}` : ""}`;
	}

	/** Replaced, not pushed: F5 and a shared link keep the choice, Back leaves the page as before. */
	function writeHash() {
		const hash = state.tab === "stop" ? stopHash() : `#${state.tab}`;
		if (location.hash !== hash) {
			history.replaceState(null, "", hash);
		}
	}

	/** "#stop/204?line=TRAM-20&dayType=WEEKEND" -> its parts; a wrong part is left out. */
	function parseHash() {
		const [path, query = ""] = location.hash.slice(1).split("?");
		const [tab, id] = path.split("/");
		const params = new URLSearchParams(query);
		const dayType = params.get("dayType");
		const mode = params.get("mode");
		return {
			tab: VIEWS.includes(tab) ? tab : "line",
			stopId: tab === "stop" && /^\d+$/.test(id ?? "") ? Number(id) : null,
			line: params.get("line") || null,
			dayType: ["WEEKDAY", "WEEKEND"].includes(dayType) ? dayType : null,
			mode: ["MEDIAN", "PERCENTILE"].includes(mode) ? mode : "MEDIAN",
		};
	}

	/** Puts the stop choice of the address into the page; the caller loads the timetable. */
	function applyStopHash(parsed) {
		state.dayTypeChosen = Boolean(parsed.dayType);
		if (parsed.dayType) {
			$("stop-day-type").value = parsed.dayType;
		}
		document.querySelectorAll("input[name=stop-mode]").forEach((radio) => {
			radio.checked = radio.value === parsed.mode;
		});
		if (parsed.stopId === null) {
			return;
		}
		if (!sameStop({ id: parsed.stopId }, state.stop)) {
			closeTrip();
			state.stop = { id: parsed.stopId };
			state.timetable = null;
			// The name comes with the answer; until then no name of another stop.
			$("stop-query").value = "";
		}
		state.stopLine = parsed.line;
		if (state.route?.key !== parsed.line) {
			state.route = null;
		}
		// Drawn now: if the stop is unknown, no timetable comes to draw it.
		renderRoutePicker();
		state.loaded.stop = false;
	}

	/** A trip is its line and scheduled time at this stop, not a trip_id. */
	const tripKey = (arrival) => `${arrival.line.type}/${arrival.line.number}/${arrival.scheduled}`;

	const HISTORY_COLUMNS = 7;

	/**
	 * "HH:MM:SS" -> "HH:MM", the seconds dropped: the minute a clock shows when the vehicle
	 * comes (12:37:40 is 12:37). The exact delay is in the next column. All scheduled times
	 * of ЦГМ are whole minutes, so they lose nothing.
	 */
	const minuteText = (clockTime) => clockTime.slice(0, 5);

	/**
	 * Expected time, exact delay and days; with 1–2 days the values are grey and marked. Without
	 * any day, the reason instead of "no data" when the API knows it.
	 */
	function estimateCells(arrival) {
		const days = { text: String(arrival.observations), className: "number" };
		if (arrival.status === "NOT_ENOUGH_DATA") {
			const noData = arrival.noData
				? { text: t(`noData.${arrival.noData}`), className: "muted reason" }
				: { text: t("stop.noData"), className: "muted number nowrap" };
			return [noData, { text: "—", className: "muted number delay-column" }, days];
		}
		const few = arrival.status === "FEW_DATA";
		const tone = few ? " muted" : "";
		const delay = formatDelay(arrival.delaySeconds);
		return [
			// The delay twice, as the headsign: under the expected time on a phone, where its column is hidden.
			{ text: minuteText(arrival.expected), className: `number${few ? "" : " strong"}${tone}`,
				children: [el("span", { className: "delay-below", text: delay })] },
			{ text: delay, className: `number nowrap delay-column${tone}` },
			few ? { text: `${days.text} `, className: "number nowrap muted",
				children: [el("span", { className: "tag", text: t("status.FEW_DATA") })] }
				: days,
		];
	}

	function renderTimetable() {
		const data = state.timetable;
		$("stop-result").hidden = !data;
		destroyChart("history");
		if (!data) {
			return;
		}
		$("stop-title").textContent = data.stop.code ? `${data.stop.name} (${data.stop.code})` : data.stop.name;
		renderLineFilter(data);
		// The counts are of the rows shown, so that they agree with the table.
		const arrivals = shownArrivals(data);
		const estimated = arrivals.filter((arrival) => arrival.status !== "NOT_ENOUGH_DATA").length;
		const few = arrivals.filter((arrival) => arrival.status === "FEW_DATA").length;
		$("stop-summary").textContent = [
			t(`dayType.${data.dayType}`),
			t(`mode.${data.mode}`),
			t("stop.summary", { trips: arrivals.length, estimated, few }),
		].join(" · ");

		const headers = [t("column.line"), { text: t("column.headsign"), className: "headsign-column" },
			{ text: t("column.scheduled"), className: "number" },
			{ text: t("column.expected"), className: "number" },
			{ text: t("column.delay"), className: "number delay-column" },
			{ text: t("column.days"), className: "number" },
			{ text: "", className: "number" }];
		const body = el("tbody");
		// Two vehicles can share a line and time (a short and a full trip); only the first row opens.
		let opened = false;
		arrivals.forEach((arrival) => {
			const key = tripKey(arrival);
			const open = !opened && state.trip?.key === key;
			opened ||= open;
			const toggle = el("button", {
				className: "row-toggle",
				text: open ? "▾" : "▸",
				attrs: { type: "button", "aria-expanded": String(open), "aria-label": t("history.open"), "data-key": key },
			});
			toggle.addEventListener("click", () => toggleTrip(arrival));
			const row = el("tr", { className: open ? "selected" : "" }, ...[
				// The headsign twice: its own column, or under the line on a phone, where the column is hidden
				// so that the expected time, the delay and the days fit without scrolling.
				{ children: [el("span", { className: "nowrap", text: lineName(arrival.line) }),
					el("span", { className: "headsign-below", text: arrival.headsign ?? "" })] },
				{ text: arrival.headsign ?? "", className: "headsign-column" },
				{ text: minuteText(arrival.scheduled), className: "number" },
				...estimateCells(arrival),
				toggle,
			].map((value) => cell("td", value)));
			row.addEventListener("click", (event) => {
				if (!event.target.closest("button")) {
					toggleTrip(arrival);
				}
			});
			body.append(row);
			if (open) {
				const panel = el("div", { className: "history", attrs: { id: "history-panel" } });
				body.append(el("tr", { className: "history-row" },
					el("td", { attrs: { colspan: String(HISTORY_COLUMNS) } }, panel)));
			}
		});
		$("stop-table").replaceChildren(tableHead(headers), body);
		renderHistory();
	}

	// ---- One trip at the stop, day by day ------------------------------------------------

	function toggleTrip(arrival) {
		const key = tripKey(arrival);
		if (state.trip?.key === key) {
			closeTrip();
		}
		else {
			state.trip = { key, line: arrival.line, scheduled: arrival.scheduled, headsign: arrival.headsign };
			state.history = null;
			state.historyError = null;
			loadHistory();
		}
		renderTimetable();
		// The table was drawn again; keep the keyboard on the same row.
		document.querySelector(`#stop-table button[data-key="${CSS.escape(key)}"]`)?.focus();
	}

	function closeTrip() {
		newSignal("history");
		state.trip = null;
		state.history = null;
		state.historyError = null;
	}

	/** With the day type, mode and period of the timetable shown, so that the two always agree. */
	async function loadHistory() {
		const data = state.timetable;
		const trip = state.trip;
		const signal = newSignal("history");
		const path = `/api/stops/${encodeURIComponent(data.stop.id)}/lines/${encodeURIComponent(trip.line.type)}/`
			+ `${encodeURIComponent(trip.line.number)}/history`;
		const params = { time: trip.scheduled, dayType: data.dayType, mode: data.mode.toLowerCase(), from: data.from, to: data.to };
		try {
			const history = await getJson(path, params, signal);
			state.history = history;
			state.historyError = null;
		}
		catch (error) {
			if (error.name === "AbortError") {
				return;
			}
			if (!(error instanceof RequestError)) {
				console.error(error);
			}
			state.history = null;
			state.historyError = error;
		}
		renderHistory();
	}

	function renderHistory() {
		destroyChart("history");
		const panel = $("history-panel");
		if (!panel || !state.trip) {
			return;
		}
		const trip = state.trip;
		const close = el("button", { className: "link-button", text: t("history.close"), attrs: { type: "button" } });
		close.addEventListener("click", () => toggleTrip(trip));
		const header = el("div", { className: "history-header" },
			el("h3", { text: [minuteText(trip.scheduled), lineName(trip.line), trip.headsign].filter(Boolean).join(" · ") }),
			close);
		const data = state.history;
		if (state.historyError) {
			panel.replaceChildren(header, el("p", { className: "message error", text: errorText(state.historyError) }));
			return;
		}
		if (!data) {
			panel.replaceChildren(header, el("p", { className: "message", text: t("loading") }));
			return;
		}
		const count = data.days.length;
		if (count === 0) {
			panel.replaceChildren(header, el("p", { className: "message", text: t("history.none") }));
			return;
		}
		// With at least one day there is always an estimate, as in the row; under 3 days it is marked.
		const estimated = data.status !== "NOT_ENOUGH_DATA";
		const summary = [t(count === 1 ? "history.days.one" : "history.days.other", { count })];
		if (estimated) {
			summary.push(`${t(`history.line.${data.mode}`)}: ${formatDelay(data.delaySeconds)}`);
		}
		if (data.status === "FEW_DATA") {
			summary.push(t("history.fewDays"));
		}
		const subtitle = el("p", { className: "subtitle", text: summary.join(" · ") });

		const canvas = el("canvas");
		const table = el("table");
		fillTable(table,
			[t("column.date"), { text: t("column.arrival"), className: "number" },
				{ text: t("column.delay"), className: "number" }],
			data.days.map((day) => [
				longDate(day.date),
				{ text: day.arrival, className: "number" },
				{ text: formatDelay(day.delaySeconds), className: "number nowrap" },
			]));
		panel.replaceChildren(header, subtitle, el("p", { className: "hint", text: t("history.earlyHint") }),
			el("div", { className: "chart-box history-chart" }, canvas),
			el("details", { className: "table-view" }, el("summary", { text: t("table.show") }),
				el("div", { className: "table-scroll" }, table)));

		applyChartTheme();
		const datasets = [{
			type: "bar",
			label: t("history.day"),
			data: data.days.map((day) => day.delaySeconds / 60),
			backgroundColor: cssVar("--series-1"),
			borderRadius: 4,
			maxBarThickness: 28,
			order: 2,
		}];
		if (estimated) {
			// The estimate of the chosen mode, the same number as in the row above.
			datasets.push({
				type: "line",
				label: t(`history.line.${data.mode}`),
				data: data.days.map(() => data.delaySeconds / 60),
				borderColor: cssVar("--text-primary"),
				borderDash: [6, 4],
				borderWidth: 2,
				pointRadius: 0,
				pointHoverRadius: 0,
				order: 1,
			});
		}
		charts.history = new Chart(canvas, {
			type: "bar",
			data: { labels: data.days.map((day) => shortDate(day.date)), datasets },
			options: {
				responsive: true,
				maintainAspectRatio: false,
				animation: false,
				interaction: { mode: "index", intersect: false },
				plugins: {
					// One series needs no legend; with the estimate line there are two.
					legend: { display: datasets.length > 1 },
					tooltip: {
						callbacks: {
							title: (items) => longDate(data.days[items[0].dataIndex].date),
							label: (context) => {
								if (context.dataset.type === "line") {
									return `${context.dataset.label}: ${formatDelay(data.delaySeconds)}`;
								}
								const day = data.days[context.dataIndex];
								return `${t("column.arrival")} ${day.arrival} · ${formatDelay(day.delaySeconds)}`;
							},
						},
					},
				},
				scales: {
					x: { grid: { display: false }, border: { color: cssVar("--axis") } },
					y: minutesAxis(t("chart.delayMinutes")),
				},
			},
		});
	}

	// ---- Use case 4: ranking -------------------------------------------------------------

	function loadRanking() {
		load("ranking", "/api/ranking", periodParams(), (data) => {
			state.ranking = data;
			if (data) {
				showPeriod(data);
				if (!data.lines.some((entry) => entry.status === "OK")) {
					showMessage("ranking", () => t("ranking.none"));
				}
			}
			renderRanking();
		});
	}

	function renderRanking() {
		const data = state.ranking;
		$("ranking-result").hidden = !data;
		destroyChart("ranking");
		if (!data) {
			return;
		}
		const ranked = data.lines.filter((entry) => entry.status === "OK");
		const notEnough = data.lines.filter((entry) => entry.status !== "OK");

		const box = $("ranking-chart-box");
		box.hidden = ranked.length === 0;
		$("ranking-table").hidden = ranked.length === 0;
		if (ranked.length) {
			box.style.height = `${ranked.length * 34 + 64}px`;
			applyChartTheme();
			charts.ranking = new Chart($("ranking-chart"), {
				type: "bar",
				data: {
					labels: ranked.map((entry) => lineName(entry.line)),
					datasets: [{
						label: t("column.deviation"),
						data: ranked.map((entry) => entry.delaySeconds / 60),
						backgroundColor: cssVar("--series-1"),
						borderRadius: 4,
						maxBarThickness: 20,
					}],
				},
				options: {
					indexAxis: "y",
					responsive: true,
					maintainAspectRatio: false,
					animation: false,
					plugins: {
						legend: { display: false },
						tooltip: {
							callbacks: {
								label: (context) => estimateText(ranked[context.dataIndex], formatDeviation),
							},
						},
					},
					scales: {
						x: { ...minutesAxis(t("chart.deviationMinutes")), ticks: { callback: (minutes) => clock(minutes * 60, false) } },
						y: { grid: { display: false }, border: { color: cssVar("--axis") } },
					},
				},
			});
			fillTable($("ranking-table"),
				[{ text: t("column.rank"), className: "number" }, t("column.line"),
					{ text: t("column.deviation"), className: "number" }, ...countHeaders()],
				ranked.map((entry, index) => [
					{ text: String(index + 1), className: "number" },
					lineName(entry.line),
					{ text: formatDeviation(entry.delaySeconds), className: "number" },
					...countCells(entry),
				]));
		}

		$("ranking-not-enough").hidden = notEnough.length === 0;
		fillTable($("ranking-not-enough-table"),
			[t("column.line"), ...countHeaders()],
			notEnough.map((entry) => [lineName(entry.line), ...countCells(entry)]));
	}

	const countHeaders = () => ["column.observations", "column.trips", "column.days"]
		.map((key) => ({ text: t(key), className: "number" }));

	const countCells = (entry) => [entry.observations, entry.trips, entry.days]
		.map((count) => ({ text: String(count), className: "number" }));

	// ---- Heat map: where along the route the line loses time ----------------------------

	function loadSegments() {
		const line = state.lines[Number($("map-line-select").value)];
		if (!line) {
			return;
		}
		const path = `/api/lines/${encodeURIComponent(line.type)}/${encodeURIComponent(line.number)}/segments`;
		const params = { ...periodParams(), dayType: state.mapDayTypeChosen ? $("map-day-type").value : "" };
		// The same line keeps its direction, found by the last stop: the most frequent route of
		// a weekday may be the other direction on a weekend.
		const previous = state.segments?.line.type === line.type && state.segments?.line.number === line.number
			? state.segments.directions[state.mapDirection]?.stops.at(-1).id
			: undefined;
		load("map", path, params, (data) => {
			state.segments = data;
			if (data) {
				showPeriod(data);
				$("map-day-type").value = data.dayType;
				state.mapDirection = Math.max(0, data.directions.findIndex((direction) => direction.stops.at(-1).id === previous));
				if (data.directions.length === 0) {
					showMessage("map", () => t("map.noTrips"));
				}
			}
			state.mapFit = true;
			renderMap();
		});
	}

	const heatStep = (hour) => (hour.status === "OK"
		? HEAT_STEPS.find((step) => hour.delaySeconds <= step.upTo)
		: HEAT_NO_DATA);

	const hourRange = (hour) => `${pad(hour)}:00–${pad(hour)}:59`;
	const segmentName = (from, to) => `${from.name} → ${to.name}`;
	const stopLabel = (stop) => (stop.code ? `${stop.name} (${stop.code})` : stop.name);

	// localStorage can be missing or blocked (private mode); the page then just forgets, as with the language.
	function storedMapBackground() {
		try {
			const stored = localStorage.getItem(MAP_BACKGROUND_KEY);
			return MAP_BACKGROUNDS.includes(stored) ? stored : MAP_BACKGROUNDS[0];
		}
		catch {
			return MAP_BACKGROUNDS[0];
		}
	}

	/** A class on the box, so it works before the map exists; the CSS greys only the tiles. */
	function setMapBackground(value, remember) {
		const background = MAP_BACKGROUNDS.includes(value) ? value : MAP_BACKGROUNDS[0];
		$("map-canvas").classList.toggle("grey-tiles", background === "grey");
		document.querySelectorAll("input[name=map-background]").forEach((radio) => {
			radio.checked = radio.value === background;
		});
		if (remember) {
			try {
				localStorage.setItem(MAP_BACKGROUND_KEY, background);
			}
			catch {
				// Not remembered, still switched.
			}
		}
	}

	function ensureMap() {
		if (leafletMap) {
			// The box may have changed size while the tab was hidden.
			leafletMap.invalidateSize();
			return;
		}
		leafletMap = L.map($("map-canvas"), { scrollWheelZoom: false }).setView(SOFIA_CENTER, 12);
		// Without internet the tiles fail quietly and the route is drawn on the plain background.
		L.tileLayer(OSM_TILES, {
			maxZoom: 19,
			attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
		}).addTo(leafletMap);
		routeLayer = L.layerGroup().addTo(leafletMap);
	}

	function renderDirectionOptions(directions) {
		const select = $("map-direction");
		select.replaceChildren(...directions.map((direction, index) => {
			const first = direction.stops[0];
			const last = direction.stops[direction.stops.length - 1];
			return el("option", {
				text: t("map.directionOption", { from: first.name, to: last.name, trips: direction.trips }),
				attrs: { value: String(index) },
			});
		}));
		select.disabled = directions.length < 2;
		select.value = String(state.mapDirection);
	}

	function renderMap() {
		const data = state.segments;
		const direction = data?.directions[state.mapDirection];
		renderDirectionOptions(data?.directions ?? []);
		$("map-result").hidden = !direction;
		$("map-hour").value = String(state.mapHour);
		$("map-hour-value").textContent = hourRange(state.mapHour);
		// Drawn when its tab is shown: a hidden box has no size.
		if (!direction || $("panel-map").hidden) {
			return;
		}
		ensureMap();
		routeLayer.clearLayers();

		const hour = state.mapHour;
		// By place along the route, not by stop id: a loop passes a stop twice.
		let at = 0;
		const pieces = direction.segments.map((segment) => {
			const from = direction.stops[at];
			const via = segment.viaStopId == null ? null : direction.stops[at + 1];
			at += via ? 2 : 1;
			return { from, via, to: direction.stops[at], estimate: segment.hours[hour] };
		});
		const latLngs = (piece) => [piece.from, piece.via, piece.to].filter(Boolean)
			.map((stop) => [stop.latitude, stop.longitude]);
		const viaText = (piece) => t("map.via", { stop: piece.via.name });
		// Three passes, so that no casing covers the colour of a neighbouring segment. The dashed
		// grey gets a light casing: its gaps stay light and the dark dashes show on any map,
		// also on the dark page without internet.
		pieces.forEach((piece) => L.polyline(latLngs(piece), {
			color: cssVar(piece.estimate.status === "OK" ? "--heat-casing" : "--heat-none-casing"),
			weight: heatStep(piece.estimate).weight + 3, lineCap: "round", interactive: false,
		}).addTo(routeLayer));
		pieces.forEach((piece) => {
			const step = heatStep(piece.estimate);
			L.polyline(latLngs(piece), {
				color: cssVar(step.color), weight: step.weight, opacity: 1, dashArray: step.dashArray, lineCap: "round",
				interactive: false,
			}).addTo(routeLayer);
		});
		// A wide invisible line is easier to point at, or to tap, than the coloured one.
		pieces.forEach((piece) => L.polyline(latLngs(piece), { weight: 20, opacity: 0 })
			.bindTooltip(() => el("div", {},
				el("div", { className: "map-tooltip-title", text: segmentName(piece.from, piece.to) }),
				...(piece.via ? [el("div", { className: "muted", text: viaText(piece) })] : []),
				el("div", { text: `${hourRange(hour)}: ${estimateText(piece.estimate, formatDelay)}` }),
				el("div", { className: "swatched" },
					el("span", { className: `heat-swatch ${heatClass(piece.estimate)}` }),
					el("span", { text: t(heatStep(piece.estimate).label) }))), { sticky: true })
			.addTo(routeLayer));
		direction.stops.forEach((stop) => L.circleMarker([stop.latitude, stop.longitude], {
			radius: 4, color: cssVar("--heat-casing"), weight: 2, fillColor: "#ffffff", fillOpacity: 1, interactive: false,
		}).addTo(routeLayer));
		// A larger invisible circle on top is easier to tap. The route picker in the stop tab
		// does the same from the keyboard.
		direction.stops.forEach((stop) => L.circleMarker([stop.latitude, stop.longitude], {
			radius: 12, stroke: false, fillOpacity: 0, className: "map-stop",
		}).bindTooltip(() => el("div", {},
			el("div", { className: "map-tooltip-title", text: stopLabel(stop) }),
			el("div", { text: t("map.openTimetable") })))
			.on("click", () => {
				// The picker starts on the direction of the map: many stops are on both.
				state.route = { key: lineKey(data.line), data: null, direction: state.mapDirection };
				openStop({ id: stop.id, code: stop.code, name: stop.name }, lineKey(data.line), data.dayType);
			})
			.addTo(routeLayer));
		if (state.mapFit) {
			leafletMap.fitBounds(L.latLngBounds(direction.stops.map((stop) => [stop.latitude, stop.longitude])),
				{ padding: [24, 24] });
			state.mapFit = false;
		}

		const estimated = pieces.filter((piece) => piece.estimate.status === "OK").length;
		$("map-summary").textContent = [
			t(`dayType.${data.dayType}`),
			t("map.summary", { estimated, segments: pieces.length }),
		].join(" · ");
		fillTable($("map-table"),
			[{ text: t("column.rank"), className: "number" }, t("column.segment"), t("column.added"),
				{ text: t("column.observations"), className: "number" }, { text: t("column.days"), className: "number" }],
			pieces.map((piece, index) => {
				const ok = piece.estimate.status === "OK";
				const swatch = el("span", { className: `heat-swatch ${heatClass(piece.estimate)}` });
				return [
					{ text: String(index + 1), className: "number" },
					piece.via
						? el("span", {}, el("span", { text: segmentName(piece.from, piece.to) }),
							el("span", { className: "muted via", text: viaText(piece) }))
						: segmentName(piece.from, piece.to),
					el("span", { className: ok ? "swatched" : "swatched muted" }, swatch,
						el("span", { text: ok ? formatDelay(piece.estimate.delaySeconds) : t(`status.${piece.estimate.status}`) })),
					{ text: String(piece.estimate.observations), className: "number" },
					{ text: String(piece.estimate.days), className: "number" },
				];
			}));
	}

	/** The legend's class for the same step: "--heat-low" -> "heat-low". */
	const heatClass = (hour) => heatStep(hour).color.slice(2);

	// ---- Tabs and language ---------------------------------------------------------------

	function loadView(view) {
		if (view === "line") {
			loadStatistics();
		}
		else if (view === "stop") {
			loadTimetable();
		}
		else if (view === "ranking") {
			loadRanking();
		}
		else {
			loadSegments();
		}
	}

	function renderView(view) {
		if (view === "line") {
			renderStatistics();
		}
		else if (view === "stop") {
			renderTimetable();
			renderStopResults();
		}
		else if (view === "ranking") {
			renderRanking();
		}
		else {
			renderMap();
		}
	}

	function showTab(view, focus = false) {
		state.tab = view;
		document.querySelectorAll("[role=tab]").forEach((tab) => {
			const selected = tab.dataset.tab === view;
			tab.setAttribute("aria-selected", String(selected));
			tab.tabIndex = selected ? 0 : -1;
			if (selected && focus) {
				tab.focus();
			}
		});
		document.querySelectorAll("[role=tabpanel]").forEach((panel) => {
			panel.hidden = panel.id !== `panel-${view}`;
		});
		writeHash();
		if (state.loaded[view]) {
			// Charts drawn while their panel was hidden have no size.
			renderView(view);
		}
		else {
			state.loaded[view] = true;
			loadView(view);
		}
	}

	function onTabKey(event) {
		const step = { ArrowRight: 1, ArrowLeft: -1 }[event.key];
		if (step) {
			const next = VIEWS[(VIEWS.indexOf(state.tab) + step + VIEWS.length) % VIEWS.length];
			showTab(next, true);
		}
	}

	function markLanguageButtons() {
		document.querySelectorAll("[data-language]").forEach((button) => {
			button.setAttribute("aria-pressed", String(button.dataset.language === I18n.language()));
		});
	}

	function switchLanguage(language) {
		I18n.setLanguage(language);
		markLanguageButtons();
		renderLineOptions();
		renderRoutePicker();
		VIEWS.forEach((view) => renderMessage(view));
		renderView(state.tab);
	}

	// ---- Start ---------------------------------------------------------------------------

	async function start() {
		I18n.apply();
		markLanguageButtons();

		document.querySelectorAll("[data-language]").forEach((button) =>
			button.addEventListener("click", () => switchLanguage(button.dataset.language)));
		document.querySelectorAll("[role=tab]").forEach((tab) => {
			tab.addEventListener("click", () => showTab(tab.dataset.tab));
			tab.addEventListener("keydown", onTabKey);
		});
		$("period-from").addEventListener("change", onPeriodChange);
		$("period-to").addEventListener("change", onPeriodChange);
		$("line-select").addEventListener("change", loadStatistics);
		$("stop-query").addEventListener("input", onSearchInput);
		$("stop-query").addEventListener("keydown", (event) => {
			if (event.key === "Escape") {
				state.stopResults = null;
				renderStopResults();
			}
		});
		$("stop-day-type").addEventListener("change", () => {
			state.dayTypeChosen = true;
			writeHash();
			if (state.stop) {
				loadTimetable();
			}
			else if (state.route) {
				loadDirections(state.route.key);
			}
		});
		document.querySelectorAll("input[name=stop-mode]").forEach((radio) =>
			radio.addEventListener("change", () => {
				writeHash();
				loadTimetable();
			}));
		$("route-line").addEventListener("change", () => {
			const key = $("route-line").value;
			state.route = key ? { key, data: null, direction: 0 } : null;
			renderRoutePicker();
			if (key) {
				loadDirections(key);
			}
		});
		$("route-direction").addEventListener("change", () => {
			state.route.direction = Number($("route-direction").value);
			renderRoutePicker();
		});
		$("route-stop").addEventListener("change", onRouteStopChange);
		$("map-line-select").addEventListener("change", loadSegments);
		$("map-direction").addEventListener("change", () => {
			state.mapDirection = Number($("map-direction").value);
			state.mapFit = true;
			renderMap();
		});
		$("map-day-type").addEventListener("change", () => {
			state.mapDayTypeChosen = true;
			loadSegments();
		});
		setMapBackground(storedMapBackground(), false);
		document.querySelectorAll("input[name=map-background]").forEach((radio) =>
			radio.addEventListener("change", () => setMapBackground(radio.value, true)));
		// The answer has all 24 hours: the slider needs no new request.
		$("map-hour").addEventListener("input", () => {
			state.mapHour = Number($("map-hour").value);
			renderMap();
		});
		// The colours of the charts come from CSS, which changes with the system theme.
		matchMedia("(prefers-color-scheme: dark)").addEventListener("change", () => renderView(state.tab));

		try {
			state.lines = await getJson("/api/lines");
			renderLineOptions();
		}
		catch (error) {
			showError("line", error);
		}
		renderRoutePicker();
		openFromHash();
		// A link or an edited address may change only the part after #.
		addEventListener("hashchange", openFromHash);
	}

	/** At start, F5 and a link: the tab, and in the stop tab the stop, line, day type and mode. */
	function openFromHash() {
		const parsed = parseHash();
		if (parsed.tab === "stop") {
			applyStopHash(parsed);
		}
		if (parsed.tab !== state.tab || !state.loaded[parsed.tab]) {
			showTab(parsed.tab);
		}
		else {
			writeHash();
		}
	}

	start();
})();
