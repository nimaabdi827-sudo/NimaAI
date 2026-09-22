package ai.nima.realestate

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class ProjectStore(context: Context) {
    private val prefs = context.getSharedPreferences("nima_projects", Context.MODE_PRIVATE)

    fun load(): List<SavedProject> = runCatching {
        val array = JSONArray(prefs.getString("items", "[]"))
        (0 until array.length()).map { i ->
            val p = array.getJSONObject(i)
            val draftsJson = p.getJSONArray("drafts")
            val drafts = (0 until draftsJson.length()).map { j ->
                val d = draftsJson.getJSONObject(j)
                Draft(d.getLong("id"), ContentType.valueOf(d.getString("type")), d.getString("title"), d.getString("body"), d.optBoolean("approved"))
            }
            SavedProject(p.getLong("id"), p.getString("district"), p.getLong("createdAt"), drafts)
        }
    }.getOrDefault(emptyList())

    fun save(projects: List<SavedProject>) {
        val array = JSONArray()
        projects.take(30).forEach { p ->
            val drafts = JSONArray()
            p.drafts.forEach { d -> drafts.put(JSONObject().put("id", d.id).put("type", d.type.name).put("title", d.title).put("body", d.body).put("approved", d.approved)) }
            array.put(JSONObject().put("id", p.id).put("district", p.district).put("createdAt", p.createdAt).put("drafts", drafts))
        }
        prefs.edit().putString("items", array.toString()).apply()
    }
}
