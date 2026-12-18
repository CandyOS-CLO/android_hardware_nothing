/*
 * SPDX-FileCopyrightText: Paranoid Android
 * SPDX-License-Identifier: Apache-2.0
 */

package co.aospa.glyph.data.source

import android.content.Context
import android.media.RingtoneManager
import android.net.Uri

/** The ringtones that have an animation, which not every ringtone picker lists. */
class GlyphRingtones(private val context: Context, private val animations: GlyphAnimations) {
    /** The address of the ringtone in use, or null if there is none. */
    val current: String?
        get() =
            RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE)
                ?.toString()

    /** The title of the ringtone in use, whether or not it has an animation. */
    val currentTitle: String?
        get() =
            RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE)
                ?.let { RingtoneManager.getRingtone(context, it) }
                ?.getTitle(context)

    /** Lists the names of the animations with the address of the ringtone each belongs to. */
    fun list(): List<Pair<String, String>> {
        val manager = RingtoneManager(context).apply { setType(RingtoneManager.TYPE_RINGTONE) }
        return manager.cursor.use { cursor ->
            List(cursor.count) { position ->
                cursor.moveToPosition(position)
                animations
                    .callFor(cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX))
                    ?.let { it to manager.getRingtoneUri(position).toString() }
            }
                .filterNotNull()
        }
    }

    /** Rings with the ringtone at [address] from now on. */
    fun use(address: String) =
        RingtoneManager.setActualDefaultRingtoneUri(
            context,
            RingtoneManager.TYPE_RINGTONE,
            Uri.parse(address),
        )
}
