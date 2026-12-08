package com.duorank.gankflashtimer.data

import android.content.Context
import com.duorank.gankflashtimer.domain.Champion
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

object ChampionRepository {
    private val gson = Gson()

    fun loadFromAssets(context: Context): List<Champion> {
        val json = context.assets.open("champions.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        return parseChampionsJson(json)
    }

    fun parseChampionsJson(json: String): List<Champion> {
        val clean = json.trimStart('\uFEFF')
        val type = object : TypeToken<List<Champion>>() {}.type
        return gson.fromJson<List<Champion>>(clean, type) ?: emptyList()
    }
}
