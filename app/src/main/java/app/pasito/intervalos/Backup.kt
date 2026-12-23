package app.pasito.intervalos

import android.content.ContentResolver
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

private const val MAX_BYTES = 4 * 1024 * 1024

private fun Plan.json() = JSONObject()
    .put("warm", warm).put("run", run).put("walk", walk).put("blocks", blocks).put("cool", cool)

private fun JSONObject.plan() = getJSONObject("plan").run {
    Plan(getInt("warm"), getInt("run"), getInt("walk"), getInt("blocks"), getInt("cool"))
}

private fun JSONObject.id() = getString("id").also { require(it.length in 1..80) }
private fun JSONObject.duration(key: String) = if (isNull(key)) null else getLong(key)

data class Backup(val preferences: Preferences, val plans: List<SavedPlan>, val workouts: List<Workout>) {
    fun encode(): String {
        val settings = with(preferences) {
            JSONObject().put("plan", plan.json()).put("voice", voice).put("vibration", vibration)
                .put("countdown", countdown).put("detailed", detailed).put("duck", duck)
                .put("weeklyGoal", weeklyGoal).put("activePlanId", activePlanId)
        }
        val library = JSONArray()
        plans.forEach {
            library.put(JSONObject().put("id", it.id).put("name", it.name).put("plan", it.plan.json()))
        }
        val history = JSONArray()
        for (w in workouts) with(w) {
            history.put(JSONObject().put("id", id).put("started", started).put("plan", plan.json())
                .put("position", position).put("phaseMs", phaseMs).put("activeMs", activeMs)
                .put("status", status.name).put("skipped", skipped).put("prepMs", prepMs)
                .put("runMs", runMs).put("walkMs", walkMs).put("effort", effort))
        }
        return JSONObject().put("format", "pasito-1").put("settings", settings)
            .put("plans", library).put("workouts", history).toString()
    }

    fun export(resolver: ContentResolver, uri: Uri) {
        val data = encode().toByteArray()
        require(data.size <= MAX_BYTES)
        checkNotNull(resolver.openOutputStream(uri, "wt")).use { it.write(data) }
        check(read(resolver, uri) == this)
    }

    companion object {
        fun read(resolver: ContentResolver, uri: Uri): Backup {
            val bytes = checkNotNull(resolver.openInputStream(uri)).buffered().use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val size = input.read(buffer)
                    if (size < 0) break
                    require(out.size() + size <= MAX_BYTES)
                    out.write(buffer, 0, size)
                }
                out.toByteArray()
            }
            return decode(bytes.toString(Charsets.UTF_8))
        }

        fun decode(text: String): Backup {
            val source = JSONObject(text)
            require(source.getString("format") == "pasito-1")
            val prefs = source.getJSONObject("settings").run {
                Preferences(1, plan(), getBoolean("voice"), getBoolean("vibration"),
                    getBoolean("countdown"), getBoolean("detailed"), getBoolean("duck"),
                    getInt("weeklyGoal").also { require(it in 1..7) },
                    optString("activePlanId").takeIf { it.length in 1..80 })
            }
            val plans = source.getJSONArray("plans").run {
                List(length()) { getJSONObject(it).run {
                    SavedPlan(id(), getString("name").also { n -> require(n.isNotBlank() && n.length <= 40) }, plan())
                } }
            }
            val workouts = source.getJSONArray("workouts").run {
                List(length()) { getJSONObject(it).run {
                    val w = Workout(id(), getLong("started"), plan(), getInt("position"),
                        getLong("phaseMs"), getLong("activeMs"), getBoolean("skipped"),
                        Status.valueOf(getString("status")), true, getLong("prepMs"),
                        duration("runMs"), duration("walkMs"), if (isNull("effort")) null else getInt("effort"))
                    require(w.session().finished && w.started in 0..253402300799999L)
                    require(w.activeMs in 0..w.plan.total() * 1000L && w.prepMs in 0..5000)
                    require(w.phaseMs in 0..w.plan.steps()[w.position].seconds * 1000L)
                    require(w.effort == null || w.effort in 1..5)
                    val run = w.runMs ?: 0L
                    val walk = w.walkMs ?: 0L
                    require(run in 0..w.activeMs && walk in 0..w.activeMs - run)
                    w
                } }
            }
            require(workouts.distinctBy { it.id }.size == workouts.size)
            require(plans.distinctBy { it.id }.size == plans.size)
            return Backup(prefs, plans, workouts)
        }
    }
}
