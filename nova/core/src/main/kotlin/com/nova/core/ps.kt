package com.nova.core

/** One passage from a book that ships with the app. */
data class Passage(
    val bookId: Int,
    val bookTitle: String,
    val heading: String?,
    val text: String,
)

/** The books the app carries, as the corpus itself reports them. */
data class CorpusFacts(val books: Int, val passages: Int)
