package org.example.navigator.data

object ManeuverIcons {
    fun resId(instr: String): Int = NavManeuver.resId(NavManeuver.kindOf(instr))
    fun kind(instr: String): ManeuverKind = NavManeuver.kindOf(instr)
}
