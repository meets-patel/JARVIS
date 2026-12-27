package com.meetpatel.jarvis.core

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.meetpatel.jarvis.data.db.DocumentChunkEntity
import com.meetpatel.jarvis.data.db.IndexedDocumentEntity
import kotlin.math.ln
import kotlin.math.sqrt

data class RagMatch(
    val documentTitle: String,
    val chunkIndex: Int,
    val content: String,
    val score: Double
)

/**
 * Pure-Kotlin Offline Retrieval-Augmented Generation (RAG) engine.
 * Splits documents into overlapping windows and indexes normalized term-frequency vectors
 * inside Room SQLite. Uses cosine similarity + IDF weighting for fast, zero-cloud search.
 */
object OfflineRagEngine {

    private val gson = Gson()
    private val mapType = object : TypeToken<Map<String, Int>>() {}.type

    private val stopWords = setOf(
        "the", "a", "an", "and", "or", "but", "in", "on", "at", "to", "for", "of", "with",
        "by", "from", "is", "are", "was", "were", "be", "been", "being", "have", "has", "had",
        "do", "does", "did", "will", "would", "could", "should", "may", "might", "that", "this",
        "these", "those", "it", "its", "as", "if", "then", "than", "so", "not", "no", "we", "you",
        "they", "he", "she", "i", "my", "your", "our", "their", "what", "when", "where", "how", "why"
    )

    fun chunkAndBuild(
        title: String,
        docType: String,
        fullText: String,
        chunkSizeChars: Int = 520,
        overlapChars: Int = 90
    ): Pair<IndexedDocumentEntity, List<DocumentChunkEntity>> {
        val cleaned = fullText.replace(Regex("""\r\n|\r"""), "\n").trim()
        val rawChunks = mutableListOf<String>()

        if (cleaned.length <= chunkSizeChars) {
            if (cleaned.isNotBlank()) rawChunks.add(cleaned)
        } else {
            var start = 0
            while (start < cleaned.length) {
                var end = (start + chunkSizeChars).coerceAtMost(cleaned.length)
                if (end < cleaned.length) {
                    val lastSpace = cleaned.lastIndexOfAny(charArrayOf('\n', '.', ' '), startIndex = end)
                    if (lastSpace > start + chunkSizeChars / 2) end = lastSpace + 1
                }
                val slice = cleaned.substring(start, end).trim()
                if (slice.length >= 20) rawChunks.add(slice)
                if (end >= cleaned.length) break
                start = (end - overlapChars).coerceAtLeast(start + 1)
            }
        }

        val chunkEntities = rawChunks.mapIndexed { idx, content ->
            val tf = tokenize(content).groupingBy { it }.eachCount()
            DocumentChunkEntity(
                documentId = 0L, // replaced when inserting parent document
                documentTitle = title,
                chunkIndex = idx + 1,
                content = content,
                termFreqJson = gson.toJson(tf)
            )
        }

        val docEntity = IndexedDocumentEntity(
            title = title,
            docType = docType,
            charCount = cleaned.length,
            chunkCount = chunkEntities.size
        )
        return docEntity to chunkEntities
    }

    fun retrieveTopK(
        query: String,
        allChunks: List<DocumentChunkEntity>,
        topK: Int = 4,
        minScore: Double = 0.08
    ): List<RagMatch> {
        if (allChunks.isEmpty()) return emptyList()
        val qTokens = tokenize(query)
        if (qTokens.isEmpty()) return emptyList()
        val qTf = qTokens.groupingBy { it }.eachCount()

        val parsedTfs: List<Map<String, Int>> = allChunks.map { chunk ->
            runCatching { gson.fromJson<Map<String, Int>>(chunk.termFreqJson, mapType) }.getOrNull().orEmpty()
        }

        val n = allChunks.size.toDouble()
        val docFreq = mutableMapOf<String, Int>()
        parsedTfs.forEach { tf ->
            tf.keys.forEach { token -> docFreq[token] = (docFreq[token] ?: 0) + 1 }
        }

        fun idf(term: String): Double {
            val df = docFreq[term] ?: 0
            return ln((n + 1.0) / (df + 0.5)) + 1.0
        }

        val qWeights = qTf.mapValues { (term, count) -> (1.0 + ln(count.toDouble())) * idf(term) }
        val qNorm = sqrt(qWeights.values.sumOf { it * it }).coerceAtLeast(1e-9)

        val lowerQuery = query.lowercase()
        val results = mutableListOf<RagMatch>()

        allChunks.forEachIndexed { idx, chunk ->
            val tf = parsedTfs[idx]
            if (tf.isEmpty()) return@forEachIndexed
            var dot = 0.0
            var dNormSq = 0.0
            tf.forEach { (term, count) ->
                val w = (1.0 + ln(count.toDouble())) * idf(term)
                dNormSq += w * w
                qWeights[term]?.let { qw -> dot += qw * w }
            }
            val cosine = if (dot > 0.0) dot / (qNorm * sqrt(dNormSq).coerceAtLeast(1e-9)) else 0.0
            // Exact phrase boost
            val phraseBoost = if (lowerQuery.length >= 4 && chunk.content.lowercase().contains(lowerQuery)) 0.25 else 0.0
            val finalScore = cosine + phraseBoost
            if (finalScore >= minScore) {
                results.add(
                    RagMatch(
                        documentTitle = chunk.documentTitle,
                        chunkIndex = chunk.chunkIndex,
                        content = chunk.content,
                        score = finalScore
                    )
                )
            }
        }

        return results.sortedByDescending { it.score }.take(topK)
    }

    fun formatCitedContext(matches: List<RagMatch>): String {
        if (matches.isEmpty()) return ""
        return matches.joinToString("\n\n") { m ->
            "[Source: ${m.documentTitle} · Chunk #${m.chunkIndex}]\n${m.content}"
        }
    }

    fun tokenize(text: String): List<String> =
        text.lowercase()
            .split(Regex("""[^\p{L}\p{N}]+"""))
            .filter { it.length >= 2 && it !in stopWords }
}
