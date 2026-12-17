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
package org.example.navigator.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import org.example.navigator.MainActivity
import org.example.navigator.R
import org.example.navigator.data.QuickPlaces

class NavWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { mgr.updateAppWidget(it, buildViews(ctx)) }
    }
    companion object {
        fun buildViews(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_nav)
            val qp = QuickPlaces(context)
            val home = qp.getHome(); val work = qp.getWork()
            val status = when {
                home == null && work == null -> "Сохраните Дом или Работу"
                home == null -> "Дом не задан"
                work == null -> "Работа не задана"
                else -> "Куда поедем?"
            }
            views.setTextViewText(R.id.widget_status, status)
            views.setOnClickPendingIntent(R.id.widget_home,
                pi(context, 101, "nav://route/home"))
            views.setOnClickPendingIntent(R.id.widget_work,
                pi(context, 102, "nav://route/work"))
            return views
        }
        private fun pi(ctx: Context, req: Int, uri: String): PendingIntent {
            val i = Intent(ctx, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = Uri.parse(uri)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            return PendingIntent.getActivity(ctx, req, i,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        fun refreshAll(context: Context) {
            try {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, NavWidgetProvider::class.java))
                if (ids.isEmpty()) return
                val v = buildViews(context)
                ids.forEach { mgr.updateAppWidget(it, v) }
            } catch (_: Throwable) {}
        }
    }
}