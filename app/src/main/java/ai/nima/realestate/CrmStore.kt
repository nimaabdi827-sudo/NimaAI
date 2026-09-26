package ai.nima.realestate

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Device-local CRM. A temporary file and rename avoid partial saves. */
class CrmStore(context: Context) {
    private val file = File(context.filesDir, "crm-v1.json")

    fun load(): CrmData = runCatching {
        val root = JSONObject(file.readText())
        val properties = root.optJSONArray("properties") ?: JSONArray()
        val clients = root.optJSONArray("clients") ?: JSONArray()
        val followUps = root.optJSONArray("followUps") ?: JSONArray()
        CrmData(
            (0 until properties.length()).map { properties.getJSONObject(it).let { p ->
                LandFile(p.getLong("id"), p.optString("title"), p.optString("district"), p.optString("area"), p.optString("price"), p.optString("use"), p.optString("deed"), p.optString("owner"), p.optString("phone"), p.optString("description"), p.optString("status", "فعال"), p.optLong("createdAt"))
            } },
            (0 until clients.length()).map { clients.getJSONObject(it).let { c ->
                ClientFile(c.getLong("id"), c.optString("name"), c.optString("phone"), c.optString("desiredDistrict"), c.optString("budget"), c.optString("notes"), c.optLong("createdAt"))
            } },
            (0 until followUps.length()).map { followUps.getJSONObject(it).let { f ->
                FollowUp(f.getLong("id"), f.optLong("clientId"), f.optLong("propertyId"), f.optString("note"), f.optLong("dueAt"), f.optBoolean("done"))
            } }
        )
    }.getOrDefault(CrmData())

    fun save(data: CrmData) {
        val root = JSONObject()
        root.put("properties", JSONArray().apply { data.properties.forEach { p -> put(JSONObject().apply {
            put("id", p.id); put("title", p.title); put("district", p.district); put("area", p.area); put("price", p.price)
            put("use", p.use); put("deed", p.deed); put("owner", p.owner); put("phone", p.phone)
            put("description", p.description); put("status", p.status); put("createdAt", p.createdAt)
        }) } })
        root.put("clients", JSONArray().apply { data.clients.forEach { c -> put(JSONObject().apply {
            put("id", c.id); put("name", c.name); put("phone", c.phone); put("desiredDistrict", c.desiredDistrict)
            put("budget", c.budget); put("notes", c.notes); put("createdAt", c.createdAt)
        }) } })
        root.put("followUps", JSONArray().apply { data.followUps.forEach { f -> put(JSONObject().apply {
            put("id", f.id); put("clientId", f.clientId); put("propertyId", f.propertyId)
            put("note", f.note); put("dueAt", f.dueAt); put("done", f.done)
        }) } })
        val temp = File(file.parentFile, "crm-v1.tmp")
        temp.writeText(root.toString())
        if (!temp.renameTo(file)) { file.writeText(root.toString()); temp.delete() }
    }
}

data class CrmData(
    val properties: List<LandFile> = emptyList(),
    val clients: List<ClientFile> = emptyList(),
    val followUps: List<FollowUp> = emptyList()
)
