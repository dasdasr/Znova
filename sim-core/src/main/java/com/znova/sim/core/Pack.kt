package com.znova.sim.core

import java.util.Properties

interface Calendar {
    fun label(tick: Tick): String
}

/** Everything a world supplies. Packs do not know each other. */
interface Pack {
    val id: String
    val version: Int
    val modules: List<SimModule>
    val calendar: Calendar
    val texts: TextCatalog

    /** Creates the first entities, sets the protagonist and schedules the first jobs. */
    fun populate(ctx: Ctx)
}

interface TextCatalog {
    fun render(text: Text, view: WorldView): String

    /** Journal entries read from the key "journal.<kind>"; the subject is available as {subject}. */
    fun entry(entry: JournalEntry, view: WorldView): String {
        val extra = entry.subject?.let { mapOf("subject" to Arg.Ref(it)) } ?: emptyMap()
        return render(Text("journal.${entry.kind}", entry.args + extra), view)
    }
}

/** Texts from a flat key=value file with {name} placeholders. A missing key shows as ⟦key⟧, never silently. */
class BundleTextCatalog(private val lines: Map<String, String>) : TextCatalog {
    fun has(key: String): Boolean = key in lines

    override fun render(text: Text, view: WorldView): String {
        val template = lines[text.key] ?: return "⟦${text.key}⟧"
        return PLACEHOLDER.replace(template) { m ->
            val name = m.groupValues[1]
            when (val a = text.args[name]) {
                null -> "⟦$name⟧"
                is Arg.Num -> a.value.toString()
                is Arg.Str -> a.value
                is Arg.Ref -> view.get(Core.NAMED, a.id)?.text ?: "#${a.id.raw}"
            }
        }
    }

    companion object {
        private val PLACEHOLDER = Regex("\\{(\\w+)\\}")

        fun fromResource(path: String, loader: ClassLoader): BundleTextCatalog {
            val stream = loader.getResourceAsStream(path) ?: error("Missing text resource $path")
            val props = Properties()
            stream.reader(Charsets.UTF_8).use { props.load(it) }
            return BundleTextCatalog(props.stringPropertyNames().associateWith { props.getProperty(it) })
        }
    }
}
