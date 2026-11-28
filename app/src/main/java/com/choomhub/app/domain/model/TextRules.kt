package com.choomhub.app.domain.model

/** Runs of spaces, tabs and line breaks. */
private val Whitespace = Regex("\\s+")

/** Text as one tidy line: every run of whitespace a single space, none at the ends. */
fun String.tidied(): String = replace(Whitespace, " ").trim()
