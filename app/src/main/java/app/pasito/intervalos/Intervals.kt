package app.pasito.intervalos

import java.util.Locale

enum class Phase(val title: String, val cue: String) {
    Warm("Calentar", "Empieza a calentar"),
    Run("Correr", "Empieza a correr"),
    Walk("Caminar", "Comienza a caminar"),
    Cool("Enfriar", "Empieza el enfriamiento")
}

data class Step(val phase: Phase, val seconds: Int, val block: Int = 0)

data class Plan(
    val warm: Int = 300,
    val run: Int = 420,
    val walk: Int = 90,
    val blocks: Int = 3,
    val cool: Int = 300
) {
    init {
        require(warm in 0..1800 && cool in 0..1800)
        require(run in 1..3600 && walk in 1..3600 && blocks in 1..30)
    }

    fun steps() = buildList {
        if (warm > 0) add(Step(Phase.Warm, warm))
        for (n in 1..blocks) {
            add(Step(Phase.Run, run, n))
            add(Step(Phase.Walk, walk, n))
        }
        if (cool > 0) add(Step(Phase.Cool, cool))
    }

    fun total() = warm + blocks * (run + walk) + cool
}

fun clock(seconds: Int): String = if (seconds < 3600)
    String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
else String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)

enum class Status { Running, Paused, Interrupted, Complete, Partial }

// El reloj solo se usa dentro del proceso. Al recuperar se usa el último punto guardado.
data class Session(
    val id: String,
    val started: Long,
    val plan: Plan,
    val anchor: Long,
    val index: Int = 0,
    val inStep: Long = 0,
    val active: Long = 0,
    val skipped: Boolean = false,
    val status: Status = Status.Running
) {
    val running get() = status == Status.Running
    val finished get() = status == Status.Complete || status == Status.Partial
    val step get() = plan.steps()[index]
    val remaining get() = step.seconds - (inStep / 1000).toInt()
    val elapsed get() = (active / 1000).toInt()

    fun tick(now: Long): Session {
        if (!running || now <= anchor) return this
        val steps = plan.steps()
        var delta = now - anchor
        var i = index
        var position = inStep
        var total = active
        while (true) {
            val left = steps[i].seconds * 1000L - position
            if (delta < left) return copy(anchor = now, index = i, inStep = position + delta, active = total + delta)
            total += left
            delta -= left
            if (i == steps.lastIndex) return copy(
                anchor = now, index = i, inStep = position + left, active = total,
                status = if (skipped) Status.Partial else Status.Complete
            )
            i++
            position = 0
        }
    }

    fun pause(now: Long) = tick(now).let { if (it.running) it.copy(status = Status.Paused) else it }
    fun resume(now: Long) = if (!running && !finished) copy(anchor = now, status = Status.Running) else this
    fun recover() = if (running) copy(status = Status.Interrupted) else this
    fun finish(now: Long) = tick(now).let { if (it.finished) it else it.copy(status = Status.Partial) }

    fun skip(now: Long): Session {
        val current = tick(now)
        // Si la fase cambió mientras se tocaba el botón, conservar la nueva.
        if (current.finished || current.index != index) return current
        if (index == plan.steps().lastIndex) return current.finish(now)
        return current.copy(index = index + 1, inStep = 0, skipped = true)
    }
}
