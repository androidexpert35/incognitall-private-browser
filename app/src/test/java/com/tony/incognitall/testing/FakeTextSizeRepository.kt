package com.tony.incognitall.testing

import com.tony.incognitall.domain.model.TextSize
import com.tony.incognitall.domain.repository.TextSizeRepository
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.IOException

/** Text size kept in memory; [stored] is what the next session would read. */
class FakeTextSizeRepository(var stored: Int = TextSize.DEFAULT) : TextSizeRepository {
    override val textSize = MutableStateFlow(TextSize.DEFAULT)
    var canSave = true

    override suspend fun load() {
        textSize.value = stored
    }

    override suspend fun save(percent: Int) {
        textSize.value = percent
        if (!canSave) throw IOException("disk full")
        stored = percent
    }
}
