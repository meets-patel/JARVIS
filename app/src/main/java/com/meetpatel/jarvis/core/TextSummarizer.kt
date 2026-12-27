package com.meetpatel.jarvis.core

import kotlin.math.ln

/**
 * Lightweight offline extractive summarizer (TF-IDF + sentence position scoring).
 * Works immediately without an LLM loaded, and pre-condenses long documents for Gemma 3 1B.
 */
object TextSummarizer {

    private val stopWords = setOf(
        "the", "a", "an", "and", "or", "but", "in", "on", "at", "to", "for", "of", "with",
        "by", "from", "is", "are", "was", "were", "be", "been", "being", "have", "has", "had",
        "do", "does", "did", "will", "would", "could", "should", "may", "might", "must",
        "that", "this", "these", "those", "it", "its", "as", "if", "then", "than", "so",
        "not", "no", "we", "you", "they", "he", "she", "i", "my", "your", "our", "their"
    )

    fun summarize(text: String, maxSentences: Int = 5): String {
        val cleaned = text.replace(Regex("""\r\n|\r"""), "\n").trim()
        if (cleaned.isEmpty()) return "The selected document contains no readable text."

        val sentences = cleaned
            .split(Regex("""(?<=[.!?।])\s+|\n{2,}"""))
            .map { it.replace(Regex("""\s+"""), " ").trim() }
            .filter { it.length >= 20 }

        if (sentences.isEmpty()) {
            return cleaned.take(600)
        }
        if (sentences.size <= maxSentences) {
            return sentences.joinToString("\n• ", prefix = "• ")
        }

        val tokenized = sentences.map { tokenize(it) }
        val docFreq = mutableMapOf<String, Int>()
        tokenized.forEach { tokens ->
            tokens.toSet().forEach { token ->
                docFreq[token] = (docFreq[token] ?: 0) + 1
            }
        }

        val numDocs = sentences.size.toDouble()
        val scored = sentences.mapIndexed { index, sentence ->
            val tokens = tokenized[index]
            if (tokens.isEmpty()) {
                Triple(index, sentence, 0.0)
            } else {
                val tf = tokens.groupingBy { it }.eachCount()
                var score = 0.0
                for ((word, count) in tf) {
                    val df = docFreq[word] ?: 1
                    val idf = ln((numDocs + 1.0) / (df + 0.5)) + 1.0
                    score += (count.toDouble() / tokens.size) * idf
                }
                // Favor leading sentences and conclusion slightly
                val positionBoost = when {
                    index == 0 -> 1.25
                    index == 1 -> 1.1
                    index == sentences.lastIndex -> 1.05
                    else -> 1.0
                }
                Triple(index, sentence, score * positionBoost)
            }
        }

        val topIndices = scored
            .sortedByDescending { it.third }
            .take(maxSentences)
            .map { it.first }
            .sorted()

        return topIndices.joinToString("\n• ", prefix = "• ") { sentences[it] }
    }

    private fun tokenize(sentence: String): List<String> =
        sentence.lowercase()
            .split(Regex("""[^\p{L}\p{N}]+"""))
            .filter { it.length > 2 && it !in stopWords }
}
