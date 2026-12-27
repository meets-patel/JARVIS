package com.meetpatel.jarvis.core

import com.google.gson.Gson
import com.meetpatel.jarvis.data.db.FlashcardEntity

/**
 * Deterministic offline Flashcard & 4-option MCQ Quiz generator.
 * Extracts factual sentences, selects high-value key terms as answers,
 * and builds cloze flashcards + realistic distractors without needing cloud AI.
 */
object FlashcardGenerator {

    private val gson = Gson()
    private val skipWords = setOf(
        "the", "and", "that", "this", "with", "from", "have", "been", "were", "will", "would",
        "could", "should", "their", "there", "which", "about", "after", "before", "other",
        "these", "those", "because", "while", "where", "using", "based", "every", "first", "second"
    )

    fun generateFromText(
        sourceTitle: String,
        text: String,
        maxCards: Int = 8
    ): List<FlashcardEntity> {
        val sentences = text
            .replace(Regex("""\[Page \d+\]"""), " ")
            .split(Regex("""(?<=[.!?।])\s+|\n{2,}"""))
            .map { it.replace(Regex("""\s+"""), " ").trim() }
            .filter { it.length in 35..220 && it.count { ch -> ch == ' ' } >= 5 }
            .distinct()

        if (sentences.isEmpty()) return emptyList()

        // Build candidate vocabulary pool from the document itself for plausible distractors
        val vocabPool = text
            .split(Regex("""[^\p{L}\p{N}-]+"""))
            .filter { it.length >= 5 && it.lowercase() !in skipWords && it.any { c -> c.isLetter() } }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key }
            .distinctBy { it.lowercase() }

        val cards = mutableListOf<FlashcardEntity>()
        val usedTerms = mutableSetOf<String>()

        for (sentence in sentences) {
            if (cards.size >= maxCards) break
            val words = sentence.split(Regex("""\s+"""))
            val target = words
                .map { it.trim(',', '.', ';', ':', '(', ')', '"', '\'', '!', '?') }
                .filter {
                    it.length >= 5 &&
                        it.lowercase() !in skipWords &&
                        it.lowercase() !in usedTerms &&
                        it.any { ch -> ch.isLetter() }
                }
                .maxByOrNull { word ->
                    // Prefer capitalized technical terms / longer nouns
                    word.length + if (word.first().isUpperCase()) 4 else 0
                } ?: continue

            usedTerms.add(target.lowercase())
            val blanked = sentence.replaceFirst(Regex(Regex.escape(target), RegexOption.IGNORE_CASE), "______")
            val distractors = vocabPool
                .filter { !it.equals(target, ignoreCase = true) }
                .shuffled(java.util.Random((sentence.hashCode() + cards.size).toLong()))
                .take(3)

            if (distractors.size < 3) {
                val fallback = listOf("Algorithm", "Protocol", "Parameter", "Context", "Component", "Framework")
                    .filter { !it.equals(target, ignoreCase = true) && distractors.none { d -> d.equals(it, ignoreCase = true) } }
                val options = (distractors + fallback).take(3).toMutableList()
                options.add(target)
                val shuffled = options.shuffled(java.util.Random(sentence.hashCode().toLong()))
                cards.add(
                    FlashcardEntity(
                        sourceTitle = sourceTitle,
                        question = "Fill in the blank:\n$blanked",
                        answer = target,
                        optionsJson = gson.toJson(shuffled),
                        correctIndex = shuffled.indexOf(target).coerceAtLeast(0)
                    )
                )
            } else {
                val options = (distractors + target).shuffled(java.util.Random(sentence.hashCode().toLong()))
                cards.add(
                    FlashcardEntity(
                        sourceTitle = sourceTitle,
                        question = "Fill in the blank:\n$blanked",
                        answer = target,
                        optionsJson = gson.toJson(options),
                        correctIndex = options.indexOf(target).coerceAtLeast(0)
                    )
                )
            }
        }
        return cards
    }
}
