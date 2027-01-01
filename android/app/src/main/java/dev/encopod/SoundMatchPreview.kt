package dev.encopod

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Main-thread override. A preview never touches saved curves, even through process death. */
internal object SoundMatchPreview {
    var gains: List<Int>? by mutableStateOf(null)
        private set
    private var owner: Any? = null

    fun start(token: Any, sample: List<Int>): Boolean {
        if (owner != null && owner !== token) return false
        require(sample.size == 10 && sample.all { it in -6..6 })
        owner = token
        gains = sample.toList()
        return true
    }

    fun owns(token: Any) = owner === token

    fun release(token: Any): Boolean {
        if (!owns(token)) return false
        clear()
        return true
    }

    fun clear() {
        gains = null
        owner = null
    }
}
