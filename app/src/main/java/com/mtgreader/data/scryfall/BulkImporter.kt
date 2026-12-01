package com.mtgreader.data.scryfall

import com.mtgreader.data.db.CardEntity
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.DecodeSequenceMode
import kotlinx.serialization.json.decodeToSequence
import java.io.FilterInputStream
import java.io.InputStream

/**
 * Streams a Scryfall bulk JSON array (hundreds of MB) without loading it into memory,
 * keeping only scannable English paper printings, and hands them over in batches.
 */
object BulkImporter {

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun import(
        input: InputStream,
        generation: Int,
        batchSize: Int = 1000,
        onBatch: suspend (List<CardEntity>) -> Unit,
    ): Int {
        var total = 0
        val batch = ArrayList<CardEntity>(batchSize)
        val sequence = ScryfallJson.decodeToSequence(input, ScryfallCard.serializer(), DecodeSequenceMode.ARRAY_WRAPPED)
        for (card in sequence) {
            if (!card.isScannable) continue
            batch += card.toEntity(CardEntity.SOURCE_BULK, generation)
            if (batch.size >= batchSize) {
                onBatch(ArrayList(batch))
                total += batch.size
                batch.clear()
            }
        }
        if (batch.isNotEmpty()) {
            onBatch(batch)
            total += batch.size
        }
        return total
    }
}

/** Counts bytes read so download/import progress can be reported. */
class CountingInputStream(input: InputStream, private val onRead: (Long) -> Unit) : FilterInputStream(input) {
    var count = 0L
        private set

    override fun read(): Int = super.read().also { if (it >= 0) advance(1) }

    override fun read(b: ByteArray, off: Int, len: Int): Int =
        super.read(b, off, len).also { if (it > 0) advance(it.toLong()) }

    private fun advance(n: Long) {
        count += n
        onRead(count)
    }
}
