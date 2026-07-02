package com.transcripto.core.data

data class ChunkedAudio(
    val segments: List<Segment>
) {
    data class Segment(
        val speakerIndex: Int,
        val chunks: List<ByteArray>
    )

    val totalChunks: Int get() = segments.sumOf { it.chunks.size }

    fun flatChunkList(): List<Pair<ByteArray, Int>> {
        return segments.flatMap { segment ->
            segment.chunks.map { it to segment.speakerIndex }
        }
    }
}
