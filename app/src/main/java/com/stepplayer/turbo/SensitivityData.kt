package com.stepplayer.turbo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** يقرأ assets/sensitivity.json المستخرج آلياً من أداة HTML. */
class SensitivityData(context: Context) {

    data class Multiplier(val factor: Double, val label: String, val note: String)
    data class Category(val key: String, val label: String, val desc: String, val max: Int)
    data class Scope(val key: String, val label: String, val hint: String, val max: Int)
    class Phone(
        val id: String, val name: String, val brand: String, val nativeHz: Int,
        val screenSpec: String, val pubg: JSONObject, val freeFire: JSONObject
    )

    private val root = JSONObject(
        context.assets.open(if (Lang.code(context) == "en") "sensitivity_en.json" else "sensitivity.json").bufferedReader().use { it.readText() }
    )

    val multipliers: Map<Int, Multiplier> = root.getJSONObject("multipliers").let { m ->
        m.keys().asSequence().associate { key ->
            val o = m.getJSONObject(key)
            key.toInt() to Multiplier(o.getDouble("factor"), o.getString("label"), o.getString("note"))
        }
    }

    val categories = root.getJSONArray("pubgCategories").objects().map {
        Category(it.getString("key"), it.getString("label"), it.getString("desc"), it.getInt("max"))
    }
    val pubgScopes = root.getJSONArray("pubgScopes").objects().map {
        Scope(it.getString("key"), it.getString("label"), it.getString("hint"), 0)
    }
    val ffScopes = root.getJSONArray("ffScopes").objects().map {
        Scope(it.getString("key"), it.getString("label"), it.getString("hint"), it.getInt("max"))
    }

    /** العشرون هاتفاً ثم "هاتف آخر" في آخر القائمة. */
    val phones: List<Phone> = root.getJSONObject("db").let { db ->
        (db.getJSONArray("phones").objects() + db.getJSONObject("defaultOther")).map {
            Phone(
                it.getString("id"), it.getString("name"), it.getString("brand"),
                it.getInt("nativeHz"), it.getString("screenSpec"),
                it.getJSONObject("pubgBase"), it.getJSONObject("freeFireBase")
            )
        }
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
}
