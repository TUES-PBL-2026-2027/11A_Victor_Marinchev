package com.latemeter.model;

import java.util.Objects;

/**
 * Един курс на линия по разписание за даден тип ден (таблица trips).
 *
 * @param id       вътрешният ключ; null, докато курсът не е записан в базата
 * @param routeId  вътрешният ключ на линията
 * @param headsign крайната спирка, изписана на превозното средство; може да липсва
 * @param active   false, ако курсът липсва в новото разписание
 */
public record Trip(Integer id, String gtfsTripId, int routeId, DayType dayType, String headsign, boolean active) {

	public Trip {
		Objects.requireNonNull(gtfsTripId, "gtfsTripId");
		Objects.requireNonNull(dayType, "dayType");
	}
}
