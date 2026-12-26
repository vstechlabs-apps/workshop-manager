package com.vstechlabs.workshop.logic

/** In-app texts mark the words that matter with stars: "Sign on *white paper*". */
object KeyWords {
    /** The text in pieces, each with whether it is a key word. */
    fun split(text: String): List<Pair<String, Boolean>> = text.split('*').mapIndexed { i, part -> part to (i % 2 == 1) }.filter { it.first.isNotEmpty() }

    fun plain(text: String) = text.replace("*", "")
}
