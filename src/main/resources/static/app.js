"use strict";

// Data from the API is put on the page only with textContent (directly or through el()),
// never with innerHTML: stop names and headsigns come from an outside source.
(() => {
	const { t } = I18n;

	const VIEWS = ["line", "stop", "ranking"];
	const HOURS = 24;
	const SEARCH_DELAY_MS = 300;
	// The colour follows the day type, not its position in the answer.
	const DAY_TYPE_COLORS = { WEEKDAY: "--series-1", WEEKEND: "--series-2" };

	const state = {
		tab: "line",
		lines: [],
		statistics: null,
		timetable: null,
		ranking: null,
		stop: null,
		stopResults: null,
		// Until the passenger chooses, the API decides (the type of today) and the page shows its answer.
		dayTypeChosen: false,
		loaded: { line: false, stop: false, ranking: false },
		// view -> { text: () => string, isError }; a function, so that it follows the language.
		messages: {},
	};
	const charts = {};
	const controllers = {};
	let searchTimer;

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
	const lineName = (line) => `${t(`vehicle.${line.type}`)} ${line.number}`;
	const pad = (number) => String(number).padStart(2, "0");

	function estimateText(item, format) {
		const value = item.status === "OK" ? format(item.delaySeconds) : t(`status.${item.status}`);
		return `${value} (${observations(item.observations)})`;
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

	/** A cell is a string or { text, className }. */
	function fillTable(table, headers, rows) {
		const cell = (tag, value) => (typeof value === "string"
			? el(tag, { text: value })
			: el(tag, { text: value.text, className: value.className }));
		table.replaceChildren(
			el("thead", {}, el("tr", {}, ...headers.map((header) => {
				const th = cell("th", header);
				th.scope = "col";
				return th;
			}))),
			el("tbody", {}, ...rows.map((cells) => el("tr", {}, ...cells.map((value) => cell("td", value))))));
	}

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
		const select = $("line-select");
		const selected = select.value;
		select.replaceChildren(...state.lines.map((line, index) =>
			el("option", { text: lineName(line), attrs: { value: String(index) } })));
		if (selected) {
			select.value = selected;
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

	function chooseStop(stop) {
		state.stop = stop;
		state.stopResults = null;
		$("stop-query").value = stop.name;
		renderStopResults();
		loadTimetable();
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
				showPeriod(data);
				$("stop-day-type").value = data.dayType;
				document.querySelectorAll("input[name=stop-mode]").forEach((radio) => {
					radio.checked = radio.value === data.mode;
				});
				if (data.arrivals.length === 0) {
					showMessage("stop", () => t("stop.noTrips"));
				}
			}
			renderTimetable();
		});
	}

	function renderTimetable() {
		const data = state.timetable;
		$("stop-result").hidden = !data;
		if (!data) {
			return;
		}
		$("stop-title").textContent = data.stop.code ? `${data.stop.name} (${data.stop.code})` : data.stop.name;
		const estimated = data.arrivals.filter((arrival) => arrival.status === "OK").length;
		$("stop-summary").textContent = [
			t(`dayType.${data.dayType}`),
			t(`mode.${data.mode}`),
			t("stop.summary", { trips: data.arrivals.length, estimated }),
		].join(" · ");
		fillTable($("stop-table"),
			[t("column.line"), t("column.headsign"),
				{ text: t("column.scheduled"), className: "number" },
				{ text: t("column.expected"), className: "number" },
				{ text: t("column.delay"), className: "number" },
				{ text: t("column.observations"), className: "number" }],
			data.arrivals.map((arrival) => {
				const ok = arrival.status === "OK";
				return [
					{ text: lineName(arrival.line), className: "nowrap" },
					arrival.headsign ?? "",
					{ text: arrival.scheduled, className: "number" },
					ok ? { text: arrival.expected, className: "number strong" }
						: { text: t(`status.${arrival.status}`), className: "muted number" },
					ok ? { text: formatDelay(arrival.delaySeconds), className: "number nowrap" }
						: { text: "—", className: "muted number" },
					{ text: String(arrival.observations), className: "number" },
				];
			}));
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
					{ text: t("column.deviation"), className: "number" },
					{ text: t("column.observations"), className: "number" }],
				ranked.map((entry, index) => [
					{ text: String(index + 1), className: "number" },
					lineName(entry.line),
					{ text: formatDeviation(entry.delaySeconds), className: "number" },
					{ text: String(entry.observations), className: "number" },
				]));
		}

		$("ranking-not-enough").hidden = notEnough.length === 0;
		fillTable($("ranking-not-enough-table"),
			[t("column.line"), { text: t("column.observations"), className: "number" }],
			notEnough.map((entry) => [lineName(entry.line), { text: String(entry.observations), className: "number" }]));
	}

	// ---- Tabs and language ---------------------------------------------------------------

	function loadView(view) {
		if (view === "line") {
			loadStatistics();
		}
		else if (view === "stop") {
			loadTimetable();
		}
		else {
			loadRanking();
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
		else {
			renderRanking();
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
		history.replaceState(null, "", `#${view}`);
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
			loadTimetable();
		});
		document.querySelectorAll("input[name=stop-mode]").forEach((radio) =>
			radio.addEventListener("change", loadTimetable));
		// The colours of the charts come from CSS, which changes with the system theme.
		matchMedia("(prefers-color-scheme: dark)").addEventListener("change", () => renderView(state.tab));

		try {
			state.lines = await getJson("/api/lines");
			renderLineOptions();
		}
		catch (error) {
			showError("line", error);
		}
		showTab(tabFromHash());
		// A link or an edited address may change only the part after #.
		addEventListener("hashchange", () => {
			if (tabFromHash() !== state.tab) {
				showTab(tabFromHash());
			}
		});
	}

	function tabFromHash() {
		const fromHash = location.hash.slice(1);
		return VIEWS.includes(fromHash) ? fromHash : "line";
	}

	start();
})();
