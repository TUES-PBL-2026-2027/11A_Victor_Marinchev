"use strict";

// The two dictionaries must have the same keys; PageTranslationsTest checks it, and that
// every code the API can return has a translation. Keep one "key": "value" per line, so
// that the test can read this file without a JavaScript engine.
// Stop names and headsigns come from ЦГМ and are never translated.
const TRANSLATIONS = {
	bg: {
		"page.title": "LateMeter – закъснения на градския транспорт в София",
		"header.tagline": "Колко закъсняват трамваите, тролейбусите и автобусите в София – по реални данни",
		"language.label": "Език",
		"tabs.label": "Раздели",
		"tab.line": "Линия по часове",
		"tab.stop": "Реалистично разписание",
		"tab.ranking": "Класация",
		"tab.map": "Карта на закъсненията",
		"period.label": "Период",
		"period.from": "От",
		"period.to": "До",
		"period.hint": "Без дати: последните 28 дни.",
		"loading": "Зареждане…",
		"line.label": "Линия",
		"line.title": "Типично закъснение по час",
		"line.subtitle": "Типичното закъснение на линията във всеки час, от всички спирки по маршрута. Един курс се брои на всяка спирка, затова до наблюденията пише от колко курса и дни са; празно място – под 3 наблюдения.",
		"line.noData": "За този период няма достатъчно данни за нито един час.",
		"chart.scheduledHour": "Час по разписание",
		"chart.delayMinutes": "Закъснение, минути",
		"chart.deviationMinutes": "Отклонение, минути",
		"table.show": "Покажи като таблица",
		"table.hour": "Час",
		"stop.search": "Спирка",
		"stop.searchPlaceholder": "Код или част от името, напр. 1806",
		"stop.searching": "Търсене…",
		"stop.noResults": "Няма намерени спирки.",
		"stop.prompt": "Потърсете спирка по код или име или я изберете по линия, посока и спирка от маршрута.",
		"stop.byLine": "Или по линия",
		"stop.chooseLine": "— изберете линия —",
		"stop.routeStop": "Спирка по маршрута",
		"stop.chooseStop": "— изберете спирка —",
		"stop.allLines": "Всички",
		"stop.dayType": "Тип ден",
		"stop.mode": "Оценка",
		"stop.summary": "Курсове: {trips}, с оценка: {estimated}, от тях с малко данни: {few}",
		"stop.noData": "Няма данни",
		"noData.FIRST_STOP": "тръгва от тук – не се измерва",
		"noData.LAST_STOP": "последна спирка на курса – не се измерва",
		"noData.STOP_NOT_MEASURED": "тук не се измерва – превозните средства не подават позиция",
		"noData.MEASURED_ELSEWHERE": "измерен на други спирки, но не и тук",
		"stop.noTrips": "На тази спирка няма курсове за избрания тип ден.",
		"mode.MEDIAN": "Типично",
		"mode.PERCENTILE": "Предпазливо (90%)",
		"mode.hint": "Типично: медианата на закъсненията. Предпазливо: закъснение, което не е надвишено в 90% от случаите.",
		"stop.estimateHint": "Кога идва всеки курс на тази спирка, по собствените му пристигания (по едно на ден); при 1–2 дни стойността е в сиво. Часът е без секундите, а точното закъснение е до него; изберете ред, за да видите курса по дни.",
		"history.open": "Курсът по дни",
		"history.close": "Затвори",
		"history.day": "Закъснение в деня",
		"history.line.MEDIAN": "Медиана на курса",
		"history.line.PERCENTILE": "Предпазлива оценка на курса (90%)",
		"history.days.one": "{count} ден с наблюдение",
		"history.days.other": "{count} дни с наблюдение",
		"history.fewDays": "под 3 дни – малко данни",
		"history.none": "Курсът не е наблюдаван в този период.",
		"history.earlyHint": "Под нулата: подраняване.",
		"column.rank": "№",
		"column.line": "Линия",
		"column.headsign": "Посока",
		"column.scheduled": "По разписание",
		"column.expected": "Очаквано",
		"column.delay": "Закъснение",
		"column.deviation": "Типично отклонение",
		"column.observations": "Наблюдения",
		"column.days": "Дни",
		"column.trips": "Курсове",
		"column.date": "Дата",
		"column.arrival": "Пристигане",
		"ranking.title": "Класация по точност",
		"ranking.subtitle": "Едно число за линията за целия период: типичното отклонение от разписанието във всички часове, без значение дали е закъснение или подраняване. Затова е по-малко от най-лошия час в „Линия по часове“.",
		"ranking.none": "За този период няма линия с достатъчно данни.",
		"ranking.notEnoughTitle": "Недостатъчно данни (под 3 наблюдения)",
		"map.direction": "Посока",
		"map.background": "Фон на картата",
		"map.background.grey": "Сива карта",
		"map.background.colour": "Цветна карта",
		"map.directionOption": "{from} → {to} · курсове: {trips}",
		"map.title": "Къде линията губи време",
		"map.subtitle": "Колко закъснение добавя линията между две съседни спирки – сравнява се един и същ курс в един и същ ден, а не натрупаното до тук. Цветът е медианата в избрания час, от поне 3 наблюдения.",
		"map.summary": "Отсечки с оценка в този час: {estimated} от {segments}",
		"map.legend": "Легенда",
		"map.bin.catchUp": "под −0:30 мин – наваксва",
		"map.bin.onTime": "−0:30 до +0:15 мин – не губи време",
		"map.bin.low": "+0:16 до +0:45 мин",
		"map.bin.medium": "+0:46 до +1:30 мин",
		"map.bin.high": "над +1:30 мин",
		"map.bin.none": "под 3 наблюдения или спирка, която не се измерва",
		"map.greyHint": "Първата и последната отсечка винаги са сиви: на първата и последната спирка пристигането не се измерва. Където превозните средства спират да подават позиция за повече от минута, спирката също не се измерва – тогава една отсечка минава през нея (например през НДК при тролейбуси 5 и 7).",
		"map.via": "през {stop} – там не се измерва",
		"map.tilesHint": "Улиците се зареждат от OpenStreetMap; без интернет се виждат само отсечките и спирките. Посочете отсечка, за да видите стойността и броя наблюдения; щракнете спирка, за да отворите разписанието ѝ за линията.",
		"map.noTrips": "Линията няма курсове за избрания тип ден.",
		"map.openTimetable": "Щракнете за разписанието на спирката за тази линия",
		"column.segment": "Отсечка",
		"column.added": "Добавено закъснение",
		"status.OK": "Достатъчно данни",
		"status.FEW_DATA": "малко данни",
		"status.NOT_ENOUGH_DATA": "Недостатъчно данни",
		"dayType.WEEKDAY": "Делник",
		"dayType.WEEKEND": "Почивен ден",
		"vehicle.BUS": "Автобус",
		"vehicle.TROLLEYBUS": "Тролейбус",
		"vehicle.TRAM": "Трамвай",
		"vehicle.METRO": "Метро",
		"unit.minutes": "{value} мин",
		"observations.one": "{count} наблюдение",
		"observations.other": "{count} наблюдения",
		"trips.one": "{count} курс",
		"trips.other": "{count} курса",
		"days.one": "{count} ден",
		"days.other": "{count} дни",
		"error.UNKNOWN_LINE": "Няма такава линия.",
		"error.UNKNOWN_STOP": "Няма такава спирка.",
		"error.UNKNOWN_PATH": "Няма такъв адрес в API-то.",
		"error.INVALID_PARAMETER": "Невалидна стойност: {parameter}.",
		"error.INVALID_PERIOD": "Невалиден период: началото не може да е след края, а периодът е най-много 366 дни.",
		"error.NETWORK": "Няма връзка със сървъра. Проверете връзката и опитайте отново.",
		"error.UNEXPECTED": "Неочаквана грешка на сървъра.",
		"parameter.from": "начална дата",
		"parameter.to": "крайна дата",
		"parameter.dayType": "тип ден",
		"parameter.mode": "оценка",
		"parameter.query": "търсене на спирка",
		"parameter.time": "час по разписание",
		"footer.data": "Данни: Център за градска мобилност (ЦГМ),",
		"footer.limits": "Първата и последната спирка на курса не се измерват; моментът на пристигане е известен с точност около 15 секунди.",
		"footer.charts": "Графики: Chart.js, лиценз",
		"footer.maps": "Карта: Leaflet, лиценз",
		"footer.tiles": "· улици:",
	},
	en: {
		"page.title": "LateMeter – Sofia public transport delays",
		"header.tagline": "How late Sofia's trams, trolleybuses and buses really are – from real data",
		"language.label": "Language",
		"tabs.label": "Sections",
		"tab.line": "Line by hour",
		"tab.stop": "Realistic timetable",
		"tab.ranking": "Ranking",
		"tab.map": "Delay map",
		"period.label": "Period",
		"period.from": "From",
		"period.to": "To",
		"period.hint": "Without dates: the last 28 days.",
		"loading": "Loading…",
		"line.label": "Line",
		"line.title": "Typical delay by hour",
		"line.subtitle": "The line's typical delay in each hour, from all stops along the route. One trip counts at every stop, so the observations also say how many trips and days they come from; a gap means fewer than 3 observations.",
		"line.noData": "Not enough data for any hour in this period.",
		"chart.scheduledHour": "Scheduled hour",
		"chart.delayMinutes": "Delay, minutes",
		"chart.deviationMinutes": "Deviation, minutes",
		"table.show": "Show as a table",
		"table.hour": "Hour",
		"stop.search": "Stop",
		"stop.searchPlaceholder": "Code or part of the name, e.g. 1806",
		"stop.searching": "Searching…",
		"stop.noResults": "No stops found.",
		"stop.prompt": "Search for a stop by code or name, or choose it by line, direction and stop along the route.",
		"stop.byLine": "Or by line",
		"stop.chooseLine": "— choose a line —",
		"stop.routeStop": "Stop along the route",
		"stop.chooseStop": "— choose a stop —",
		"stop.allLines": "All",
		"stop.dayType": "Day type",
		"stop.mode": "Estimate",
		"stop.summary": "Trips: {trips}, with an estimate: {estimated}, of them with few data: {few}",
		"stop.noData": "No data",
		"noData.FIRST_STOP": "starts here – not measured",
		"noData.LAST_STOP": "last stop of the trip – not measured",
		"noData.STOP_NOT_MEASURED": "not measured here – vehicles send no position",
		"noData.MEASURED_ELSEWHERE": "measured at other stops, but not here",
		"stop.noTrips": "No trips at this stop for the chosen day type.",
		"mode.MEDIAN": "Typical",
		"mode.PERCENTILE": "Cautious (90%)",
		"mode.hint": "Typical: the median delay. Cautious: a delay that is not exceeded in 90% of cases.",
		"stop.estimateHint": "When each trip comes to this stop, from its own arrivals (one per day); with 1–2 days the value is grey. The time is shown without seconds, with the exact delay next to it; choose a row to see the trip day by day.",
		"history.open": "The trip day by day",
		"history.close": "Close",
		"history.day": "Delay on the day",
		"history.line.MEDIAN": "Median of the trip",
		"history.line.PERCENTILE": "Cautious estimate of the trip (90%)",
		"history.days.one": "{count} day observed",
		"history.days.other": "{count} days observed",
		"history.fewDays": "fewer than 3 days – few data",
		"history.none": "This trip was not observed in this period.",
		"history.earlyHint": "Below zero: early.",
		"column.rank": "#",
		"column.line": "Line",
		"column.headsign": "Direction",
		"column.scheduled": "Scheduled",
		"column.expected": "Expected",
		"column.delay": "Delay",
		"column.deviation": "Typical deviation",
		"column.observations": "Observations",
		"column.days": "Days",
		"column.trips": "Trips",
		"column.date": "Date",
		"column.arrival": "Arrival",
		"ranking.title": "Punctuality ranking",
		"ranking.subtitle": "One number per line for the whole period: the typical deviation from the timetable over all hours, early or late alike. That is why it is smaller than the worst hour in “Line by hour”.",
		"ranking.none": "No line has enough data for this period.",
		"ranking.notEnoughTitle": "Not enough data (fewer than 3 observations)",
		"map.direction": "Direction",
		"map.background": "Map background",
		"map.background.grey": "Grey map",
		"map.background.colour": "Colour map",
		"map.directionOption": "{from} → {to} · trips: {trips}",
		"map.title": "Where the line loses time",
		"map.subtitle": "How much delay the line adds between two neighbouring stops – the same trip on the same day is compared, not the delay built up so far. The colour is the median in the chosen hour, from at least 3 observations.",
		"map.summary": "Segments with an estimate in this hour: {estimated} of {segments}",
		"map.legend": "Legend",
		"map.bin.catchUp": "under −0:30 min – catching up",
		"map.bin.onTime": "−0:30 to +0:15 min – no time lost",
		"map.bin.low": "+0:16 to +0:45 min",
		"map.bin.medium": "+0:46 to +1:30 min",
		"map.bin.high": "over +1:30 min",
		"map.bin.none": "fewer than 3 observations, or a stop that is not measured",
		"map.greyHint": "The first and the last segment are always grey: arrivals at the first and the last stop are not measured. Where vehicles stop sending their position for more than a minute, the stop is not measured either – one segment then crosses it (for example via НДК on trolleybuses 5 and 7).",
		"map.via": "via {stop} – not measured there",
		"map.tilesHint": "The streets come from OpenStreetMap; without internet only the segments and stops are shown. Point at a segment to see its value and the number of observations; click a stop to open its timetable for the line.",
		"map.noTrips": "The line has no trips for the chosen day type.",
		"map.openTimetable": "Click for the stop's timetable for this line",
		"column.segment": "Segment",
		"column.added": "Added delay",
		"status.OK": "Enough data",
		"status.FEW_DATA": "few data",
		"status.NOT_ENOUGH_DATA": "Not enough data",
		"dayType.WEEKDAY": "Weekday",
		"dayType.WEEKEND": "Weekend",
		"vehicle.BUS": "Bus",
		"vehicle.TROLLEYBUS": "Trolleybus",
		"vehicle.TRAM": "Tram",
		"vehicle.METRO": "Metro",
		"unit.minutes": "{value} min",
		"observations.one": "{count} observation",
		"observations.other": "{count} observations",
		"trips.one": "{count} trip",
		"trips.other": "{count} trips",
		"days.one": "{count} day",
		"days.other": "{count} days",
		"error.UNKNOWN_LINE": "No such line.",
		"error.UNKNOWN_STOP": "No such stop.",
		"error.UNKNOWN_PATH": "No such address in the API.",
		"error.INVALID_PARAMETER": "Invalid value: {parameter}.",
		"error.INVALID_PERIOD": "Invalid period: the start cannot be after the end, and the period is at most 366 days.",
		"error.NETWORK": "Cannot reach the server. Check the connection and try again.",
		"error.UNEXPECTED": "Unexpected server error.",
		"parameter.from": "start date",
		"parameter.to": "end date",
		"parameter.dayType": "day type",
		"parameter.mode": "estimate",
		"parameter.query": "stop search",
		"parameter.time": "scheduled time",
		"footer.data": "Data: Sofia Urban Mobility Centre (ЦГМ),",
		"footer.limits": "The first and the last stop of a trip are not measured; the moment of arrival is known to about 15 seconds.",
		"footer.charts": "Charts: Chart.js, license",
		"footer.maps": "Map: Leaflet, license",
		"footer.tiles": "· streets:",
	},
};

const I18n = (() => {
	const STORAGE_KEY = "latemeter.language";
	const DEFAULT_LANGUAGE = "bg";
	let language = readStoredLanguage();

	// localStorage can be missing or blocked (private mode); the page then just forgets.
	function readStoredLanguage() {
		try {
			const stored = localStorage.getItem(STORAGE_KEY);
			return stored in TRANSLATIONS ? stored : DEFAULT_LANGUAGE;
		}
		catch {
			return DEFAULT_LANGUAGE;
		}
	}

	function setLanguage(value) {
		language = value in TRANSLATIONS ? value : DEFAULT_LANGUAGE;
		try {
			localStorage.setItem(STORAGE_KEY, language);
		}
		catch {
			// Not remembered, still switched.
		}
		apply();
	}

	/** A missing key shows the key itself, so the mistake is visible on the page. */
	function t(key, values = {}) {
		const text = TRANSLATIONS[language][key];
		if (text === undefined) {
			console.warn("Missing translation:", language, key);
			return key;
		}
		return text.replace(/\{(\w+)\}/g, (match, name) => (name in values ? String(values[name]) : match));
	}

	/** Static texts: data-i18n sets textContent, never innerHTML. */
	function apply(root = document) {
		document.documentElement.lang = language;
		document.title = t("page.title");
		root.querySelectorAll("[data-i18n]").forEach((element) => {
			element.textContent = t(element.dataset.i18n);
		});
		root.querySelectorAll("[data-i18n-placeholder]").forEach((element) => {
			element.placeholder = t(element.dataset.i18nPlaceholder);
		});
		root.querySelectorAll("[data-i18n-aria-label]").forEach((element) => {
			element.setAttribute("aria-label", t(element.dataset.i18nAriaLabel));
		});
	}

	return {
		t,
		has: (key) => key in TRANSLATIONS[language],
		apply,
		setLanguage,
		language: () => language,
	};
})();
