package com.example.guitartuner.music

import android.content.Context
import android.util.Log
import org.json.JSONArray

/** A tuning system: cents to add to each pitch class C..B relative to equal temperament. */
data class Temperament(val id: String, val name: String, val shifts: DoubleArray) {
    override fun equals(other: Any?) = other is Temperament && other.id == id
    override fun hashCode() = id.hashCode()
}

/** Temperaments from assets/temperaments.json (equal temperament first). */
object Temperaments {

    private const val ASSET = "temperaments.json"
    private val KEYS = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

    val EQUAL = Temperament("1", "Equal tempered", DoubleArray(12))

    @Volatile private var cached: List<Temperament>? = null

    fun all(context: Context): List<Temperament> = cached ?: synchronized(this) {
        cached ?: load(context).also { cached = it }
    }

    fun byId(context: Context, id: String?): Temperament = all(context).firstOrNull { it.id == id } ?: EQUAL

    private fun load(context: Context): List<Temperament> = try {
        context.assets.open(ASSET).bufferedReader().use { parse(it.readText()) }.ifEmpty { listOf(EQUAL) }
    } catch (e: Exception) {
        Log.w("Temperaments", "Cannot read $ASSET", e)
        listOf(EQUAL)
    }

    fun parse(json: String): List<Temperament> {
        val array = JSONArray(json)
        return (0 until array.length()).mapNotNull { i ->
            val o = array.getJSONObject(i)
            val shifts = o.optJSONObject("shifts") ?: return@mapNotNull null
            Temperament(o.optString("id"), o.optString("name"), DoubleArray(12) { k -> shifts.optDouble(KEYS[k], 0.0) })
        }
    }
}
