package dev.sevenmod.higurashi.data

data class ChapterDef(
    val id: Int,
    val title: String,
    val jp: String,
    val subtitle: String,
    val keywords: List<String>,
    val accent: Long
)

object Chapters {
    val ALL = listOf(
        ChapterDef(1, "Onikakushi", "鬼隠し編", "Question Arc 1", listOf("onikakushi"), 0xFFC2303B),
        ChapterDef(2, "Watanagashi", "綿流し編", "Question Arc 2", listOf("watanagashi"), 0xFF2F7BC2),
        ChapterDef(3, "Tatarigoroshi", "祟殺し編", "Question Arc 3", listOf("tatarigoroshi"), 0xFF3F9D62),
        ChapterDef(4, "Himatsubushi", "暇潰し編", "Question Arc 4", listOf("himatsubushi"), 0xFFB07A2A),
        ChapterDef(5, "Meakashi", "目明し編", "Answer Arc 1", listOf("meakashi"), 0xFF8B3FB0),
        ChapterDef(6, "Tsumihoroboshi", "罪滅し編", "Answer Arc 2", listOf("tsumihoroboshi"), 0xFFC25B2F),
        ChapterDef(7, "Minagoroshi", "皆殺し編", "Answer Arc 3", listOf("minagoroshi"), 0xFF2F9FB0),
        ChapterDef(8, "Matsuribayashi", "祭囃し編", "Answer Arc 4", listOf("matsuribayashi"), 0xFFB0962F),
        ChapterDef(
            9, "Console Arcs", "Rei / Hou+", "Saikoroshi and friends",
            listOf("rei", "saikoroshi", "batsukoishi", "hajisarashi", "someutsushi",
                "kageboushi", "tsukiotoshi", "miotsukushi", "hou"),
            0xFF6A6F7A
        )
    )

    val UNKNOWN = ChapterDef(0, "Unknown chapter", "", "Detected from folder name", emptyList(), 0xFF555B66)

    fun byId(id: Int): ChapterDef = ALL.firstOrNull { it.id == id } ?: UNKNOWN

    /** Works out which chapter a StreamingAssets folder holds, from its script names. */
    fun detect(scriptNames: List<String>, folderHint: String): ChapterDef {
        val lower = scriptNames.map { it.lowercase() }
        for (def in ALL) {
            if (def.keywords.any { k -> lower.any { it.startsWith(k) || it.contains(k) } }) return def
        }
        val hint = folderHint.lowercase()
        Regex("higurashiep0*(\\d+)").find(hint)?.let { m ->
            val n = m.groupValues[1].toIntOrNull() ?: 0
            if (n in 1..9) return byId(n)
        }
        for (def in ALL) if (def.keywords.any { hint.contains(it) }) return def
        return UNKNOWN
    }
}
