/*
 * Navigator - Android навигатор
 * Copyright (C) 2026 Profanya
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package org.example.navigator.data

import org.json.JSONObject

object AddressFormatter {

    private val streetSuffixes = listOf(
        "улица", "ул.", "проспект", "пр-т", "просп.", "переулок", "пер.",
        "шоссе", "проезд", "бульвар", "б-р", "площадь", "пл.",
        "набережная", "наб.", "тупик", "аллея", "тракт", "просека"
    )

    /** Основной метод: "Кавказская 7, Левокумское" */
    fun format(rawDisplay: String, address: JSONObject?): String {
        if (address != null) {
            val house = address.optString("house_number", "").trim()
            val road = address.optString("road", "").trim()
            val locality = sequenceOf("village", "town", "city", "hamlet", "suburb", "municipality")
                .map { address.optString(it, "").trim() }
                .firstOrNull { it.isNotBlank() } ?: ""
            val street = cleanStreet(road)
            val sb = StringBuilder()
            if (street.isNotBlank()) {
                sb.append(street)
                if (house.isNotBlank()) sb.append(" ").append(house)
            } else if (house.isNotBlank()) {
                sb.append(house)
            }
            if (locality.isNotBlank() && !locality.equals(street, true)) {
                if (sb.isNotEmpty()) sb.append(", ")
                sb.append(locality)
            }
            if (sb.isNotEmpty()) return sb.toString()
        }
        val parts = rawDisplay.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size < 2) return rawDisplay
        var house = ""; var street = ""; var locality = ""
        for (p in parts) {
            val pl = p.lowercase()
            if (house.isEmpty() && p.matches(Regex("^\\d+[а-яa-z]?$", RegexOption.IGNORE_CASE))) {
                house = p; continue
            }
            if (street.isEmpty() && streetSuffixes.any { pl.contains(it) }) {
                street = cleanStreet(p); continue
            }
            if (locality.isEmpty() && p.length in 3..40 && !pl.contains("район")
                && !pl.contains("область") && !pl.contains("край")
                && !pl.contains("россия") && !pl.contains("федерация")) {
                locality = p
            }
        }
        val sb = StringBuilder()
        if (street.isNotBlank()) {
            sb.append(street)
            if (house.isNotBlank()) sb.append(" ").append(house)
        } else if (house.isNotBlank()) sb.append(house)
        if (locality.isNotBlank() && locality != street) {
            if (sb.isNotEmpty()) sb.append(", ")
            sb.append(locality)
        }
        return if (sb.isEmpty()) rawDisplay else sb.toString()
    }

    /** Только номер дома, если есть в address. Иначе — из display_name по regex. */
    fun houseNumber(rawDisplay: String, address: JSONObject?): String? {
        address?.optString("house_number", "")?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        // Fallback: ищем "N" среди частей display_name
        for (p in rawDisplay.split(",").map { it.trim() }) {
            if (p.matches(Regex("^\\d+[а-яa-z]?$", RegexOption.IGNORE_CASE))) return p
        }
        return null
    }

    private fun cleanStreet(s: String): String {
        var r = s.trim()
        for (suf in streetSuffixes) {
            r = r.replace(Regex("\\s+${Regex.escape(suf)}\\s*$", RegexOption.IGNORE_CASE), "").trim()
            r = r.replace(Regex("^${Regex.escape(suf)}\\s+", RegexOption.IGNORE_CASE), "").trim()
        }
        return r
    }
}