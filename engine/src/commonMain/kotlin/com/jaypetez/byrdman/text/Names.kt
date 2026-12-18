package com.jaypetez.byrdman.text

import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.StageDef

/**
 * `:core`'s own names (#17 stage 3): each stage's, bonus stage's and the credits flight's. Their
 * English stays in the level files (`stages.txt`, `bonus.txt`, `credits.txt`), the one place a
 * rename happens, so [English] doesn't copy them; a table translates one under its stage's key
 * ([key]: "1-5" is `stage_name_1_5`). `:core` never asks for them: the names are only drawn.
 */
object Names {
    /** Stage [id]'s key ("1-B" is `stage_name_1_b`): snake case, legal as an Android resource name. */
    fun key(id: String): String = "stage_name_" + id.lowercase().map { if (it in 'a'..'z' || it in '0'..'9') it else '_' }.joinToString("")

    /** [stage]'s name: the table's, else its English from the level files. */
    fun of(stage: StageDef): String = Text.lookup(key(stage.id)) ?: stage.name

    /** Every name in [content] by its key, with its English: what a table translates (stage 4 builds the files from it). */
    fun english(content: Content = Content.default): Map<String, String> =
        (content.stages + content.bonus + listOfNotNull(content.credits)).filter { it.name.isNotBlank() }.associate { key(it.id) to it.name }
}
