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
package org.example.navigator.ui.map

import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.BackgroundLayer
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.Layer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.layers.PropertyFactory

object MapStyleExpressive {

    private const val Background = "#E8F5E9"
    private const val Water      = "#A5D6A7"
    private const val Waterway   = "#81C784"
    private const val Park       = "#C8E6C9"
    private const val Wood       = "#A5D6A7"
    private const val Building   = "#DCEDDC"
    private const val Road       = "#FFFFFF"
    private const val RoadMinor  = "#F1F8F1"
    private const val RoadPath   = "#C8E6C9"
    private const val Rail       = "#B0BEB0"
    private const val Boundary   = "#2E7D32"
    private const val TextColor  = "#1B3D1B"
    private const val TextHalo   = "#E8F5E9"

    fun apply(style: Style) {
        val ids = style.layers.map { it.id }
        for (id in ids) {
            val L = id.lowercase()
            val layer = style.getLayer(id) ?: continue
            when {
                L == "background" -> setBg(layer, Background)
                L == "water" || L.startsWith("water_") -> setFill(layer, Water)
                L.startsWith("waterway") -> setLine(layer, Waterway)
                L == "landcover_grass" || L == "landcover_grass_low_zoom" -> setFill(layer, Park)
                L == "landcover_wood" || L == "landcover_wood_low_zoom" -> setFill(layer, Wood)
                L == "park" -> setFill(layer, Park)
                L == "building" || L.startsWith("building") -> setFill(layer, Building)
                L == "transportation" -> setLine(layer, Road)
                L == "road_minor" || L == "road_service" -> setLine(layer, RoadMinor)
                L == "road_path" || L == "road_pedestrian" -> setLine(layer, RoadPath)
                L == "railway" || L == "rail" -> setLine(layer, Rail)
                L == "boundary_state" || L == "boundary_country" || L == "boundary" -> setLine(layer, Boundary)
                L.contains("label") || L.startsWith("place_") || L.startsWith("poi") ||
                    L == "housenumber" || L == "transportation_name" || L == "water_name" -> {
                    setTextColor(layer, TextColor); setTextHalo(layer, TextHalo)
                }
            }
        }
    }

    private fun setBg(l: Layer, hex: String) { if (l is BackgroundLayer) l.setProperties(PropertyFactory.backgroundColor(hex)) }
    private fun setFill(l: Layer, hex: String) {
        when (l) {
            is FillLayer -> l.setProperties(PropertyFactory.fillColor(hex))
            is CircleLayer -> l.setProperties(PropertyFactory.circleColor(hex))
            else -> {}
        }
    }
    private fun setLine(l: Layer, hex: String) { if (l is LineLayer) l.setProperties(PropertyFactory.lineColor(hex)) }
    private fun setTextColor(l: Layer, hex: String) { if (l is SymbolLayer) l.setProperties(PropertyFactory.textColor(hex)) }
    private fun setTextHalo(l: Layer, hex: String) { if (l is SymbolLayer) l.setProperties(PropertyFactory.textHaloColor(hex)) }
}
