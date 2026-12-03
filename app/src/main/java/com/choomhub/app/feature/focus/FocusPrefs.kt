package com.choomhub.app.feature.focus

import android.content.Context
import androidx.core.content.edit
import com.choomhub.app.domain.model.FocusRules
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** The laptop's own settings, kept on this phone: your daily goal, the break nudge, opening it as you sit down, and dimming. */
@Singleton
class FocusPrefs @Inject constructor(@ApplicationContext private val context: Context) {
    private val prefs get() = context.getSharedPreferences("focus_room", Context.MODE_PRIVATE)

    private val _goalHours = MutableStateFlow(prefs.getInt(KEY_GOAL, FocusRules.DEFAULT_GOAL_HOURS).coerceIn(1, FocusRules.MAX_GOAL_HOURS))
    val goalHours: StateFlow<Int> = _goalHours

    private val _breakNudge = MutableStateFlow(prefs.getBoolean(KEY_NUDGE, false))
    val breakNudge: StateFlow<Boolean> = _breakNudge

    private val _laptopOnSit = MutableStateFlow(prefs.getBoolean(KEY_ON_SIT, false))
    val laptopOnSit: StateFlow<Boolean> = _laptopOnSit

    private val _autoDim = MutableStateFlow(prefs.getBoolean(KEY_DIM, false))

    /** The laptop dims when it's been left alone a minute. Off until you turn it on. */
    val autoDim: StateFlow<Boolean> = _autoDim

    fun setGoalHours(hours: Int) {
        _goalHours.value = hours.coerceIn(1, FocusRules.MAX_GOAL_HOURS)
        prefs.edit { putInt(KEY_GOAL, _goalHours.value) }
    }

    fun setBreakNudge(on: Boolean) {
        _breakNudge.value = on
        prefs.edit { putBoolean(KEY_NUDGE, on) }
    }

    fun setLaptopOnSit(on: Boolean) {
        _laptopOnSit.value = on
        prefs.edit { putBoolean(KEY_ON_SIT, on) }
    }

    fun setAutoDim(on: Boolean) {
        _autoDim.value = on
        prefs.edit { putBoolean(KEY_DIM, on) }
    }

    private companion object {
        const val KEY_GOAL = "goal_hours"
        const val KEY_NUDGE = "break_nudge"
        const val KEY_ON_SIT = "laptop_on_sit"
        const val KEY_DIM = "laptop_dim"
    }
}
