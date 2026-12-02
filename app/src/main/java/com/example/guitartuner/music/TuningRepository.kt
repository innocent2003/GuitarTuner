package com.example.guitartuner.music

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject

/**
 * Tunings from assets/tunings.json (all instruments), with the built-in [Notes.TUNINGS] as a
 * fallback if the file is missing or unreadable.
 *
 * Each entry: id, instrumentName, instrumentType, category, subCategory, name, notes
 * (scientific pitch, e.g. "E2", "C#3"), soundPrefix (res/raw sample prefix), isPremium.
 */
class TuningRepository private constructor(val tunings: List<Tuning>) {

    /** Instruments in file order, e.g. "Guitar 6-string", "Ukulele Soprano". */
    val instruments: List<String> = tunings.map { it.instrumentLabel }.distinct()

    fun forInstrument(label: String): List<Tuning> = tunings.filter { it.instrumentLabel == label }

    fun byId(id: Int): Tuning? = tunings.firstOrNull { it.id == id }

    val default: Tuning get() = tunings.first()

    companion object {
        private const val TAG = "TuningRepository"
        const val ASSET = "tunings.json"

        @Volatile private var instance: TuningRepository? = null

        fun get(context: Context): TuningRepository = instance ?: synchronized(this) {
            instance ?: load(context).also { instance = it }
        }

        private fun load(context: Context): TuningRepository {
            val parsed = try {
                context.assets.open(ASSET).bufferedReader().use { parse(it.readText()) }
            } catch (e: Exception) {
                Log.w(TAG, "Cannot read $ASSET, using built-in tunings", e)
                emptyList()
            }
            return TuningRepository(parsed.ifEmpty { Notes.TUNINGS })
        }

        /** Parses the JSON array; entries with no valid notes are skipped. */
        fun parse(json: String): List<Tuning> {
            val array = JSONArray(json)
            return (0 until array.length()).mapNotNull { i -> parseEntry(array.getJSONObject(i)) }
        }

        private fun parseEntry(o: JSONObject): Tuning? {
            val notes = o.optJSONArray("notes") ?: return null
            val strings = (0 until notes.length()).mapNotNull { Notes.parse(notes.getString(it)) }
                .map { GuitarString(it) }
            if (strings.isEmpty() || strings.size != notes.length()) return null
            val category = o.optStringOrNull("category").orEmpty()
            val name = o.optStringOrNull("name") ?: category.ifEmpty { "Tuning ${o.optInt("id")}" }
            return Tuning(
                name = name,
                strings = strings,
                id = o.optInt("id"),
                instrument = o.optStringOrNull("instrumentName").orEmpty(),
                instrumentType = o.optStringOrNull("instrumentType").orEmpty(),
                category = category,
                subCategory = o.optStringOrNull("subCategory"),
                soundPrefix = o.optStringOrNull("soundPrefix") ?: "guitar",
                isPremium = o.optBoolean("isPremium", false),
            )
        }

        /** JSON null and missing keys both become null (optString would return "null"). */
        private fun JSONObject.optStringOrNull(key: String): String? =
            if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }
    }
}
