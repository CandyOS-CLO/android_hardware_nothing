/*
 * SPDX-FileCopyrightText: Paranoid Android
 * SPDX-License-Identifier: Apache-2.0
 */

package co.aospa.glyph.data.source

import android.content.Context
import android.media.RingtoneManager
import android.util.Log
import co.aospa.glyph.R
import co.aospa.glyph.Utils.OGGParser
import co.aospa.glyph.system.GlyphLights

/**
 * The csv animations, at the pace the lights keep. Each line is one frame, with a level per light.
 *
 * Reading throws [java.io.IOException] where an animation cannot be read.
 */
class GlyphAnimations(private val context: Context, private val config: GlyphConfig) {
    companion object {
        private const val TAG = "GlyphAnimations"
    }

    private val assets = context.assets

    private val defaultCall = context.getString(R.string.config_defaultCallAnimation)
    private val defaultNotification =
        context.getString(R.string.config_defaultNotificationAnimation)

    /** The ringtones to choose from. */
    val calls: Array<String> by lazy { list("call") }

    /** The notification animations to choose from. */
    val notifications: Array<String> by lazy { list("notification") }

    /** Reads a ringtone, falling back to the default. */
    fun readCall(name: String, useSynced: Boolean = true): List<List<String>> =
        (if (useSynced) synced(RingtoneManager.TYPE_RINGTONE, "call", calls) else null)
            ?: readAsset("call/${if (name in calls) name else defaultCall}.csv")

    /** Reads a notification animation, falling back to the default. */
    fun readNotification(name: String, useSynced: Boolean = true): List<List<String>> {
        val animation = if (name in notifications) name else defaultNotification
        val synced =
            if (useSynced) {
                synced(RingtoneManager.TYPE_NOTIFICATION, "notification", notifications)
            } else {
                null
            }
        return synced ?: readAsset("notification/$animation.csv")
    }

    /** Reads an animation by name, wherever it lives and whatever the system tone. */
    fun read(name: String): List<List<String>> =
        when (name) {
            in calls -> readCall(name, useSynced = false)
            in notifications -> readNotification(name, useSynced = false)
            else -> readAsset("$name.csv")
        }

    private fun readAsset(path: String): List<List<String>> =
        assets.open(path).reader().useLines { lines ->
            lines.map(::parseLine).toList().pacedTo(GlyphLights.FRAME_PERIOD)
        }

    /** Reads the animation that goes with the current system tone, where there is one. */
    private fun synced(type: Int, directory: String, names: Array<String>): List<List<String>>? {
        val uri = RingtoneManager.getActualDefaultRingtoneUri(context, type) ?: return null
        return try {
            val tone = context.contentResolver.openInputStream(uri)?.use(::OGGParser) ?: return null
            embedded(tone)
                ?: tone.metadata["TITLE"]
                    ?.let { title -> names.matching(title) }
                    ?.let { readAsset("$directory/$it.csv") }
        } catch (e: Exception) {
            Log.d(TAG, "The selected tone has no compatible Glyph animation", e)
            null
        }
    }

    /** Reads valid Glyph CSV embedded in a tone, where it carries any. */
    private fun embedded(tone: OGGParser): List<List<String>>? {
        // Any other tone may name its author here.
        val csv = runCatching { tone.animation }.getOrNull() ?: return null
        return csv.lineSequence()
            .filter { it.isNotBlank() }
            .map(::parseLine)
            .toList()
            .takeIf { frames -> frames.isNotEmpty() && frames.all { config.frameOf(it) != null } }
            ?.pacedTo(GlyphLights.FRAME_PERIOD)
    }

    /** Finds the animation of the ringtone with this title, where there is one. */
    fun callFor(title: String): String? = calls.matching(title)

    private fun Array<String>.matching(title: String) =
        firstOrNull { it.toToneKey() == title.toToneKey() }

    /** Tones are titled "woo yeh" and "oi!" for "Woo Yeh" and "Oi". */
    private fun String.toToneKey() = filter(Char::isLetterOrDigit).lowercase()

    private fun parseLine(line: String) =
        line.replace(" ", "").removeSuffix(",").split(",")

    private fun list(directory: String): Array<String> =
        assets.list(directory).orEmpty().map { it.removeSuffix(".csv") }.toTypedArray()
}
