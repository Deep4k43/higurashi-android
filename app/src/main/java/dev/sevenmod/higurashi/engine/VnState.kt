package dev.sevenmod.higurashi.engine

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import dev.sevenmod.higurashi.data.BacklogLine

class Sprite(
    name: String,
    image: ImageBitmap?,
    xFraction: Float,
    alpha: Float,
    scale: Float
) {
    var name by mutableStateOf(name)
    var image by mutableStateOf(image)
    var xFraction by mutableFloatStateOf(xFraction)
    var alpha by mutableFloatStateOf(alpha)
    var scale by mutableFloatStateOf(scale)
    var yFraction by mutableFloatStateOf(0f)
}

data class Choice(val text: String, val target: String)

class VnState {
    var bgImage by mutableStateOf<ImageBitmap?>(null)
    var bgName by mutableStateOf("")
    var prevBgImage by mutableStateOf<ImageBitmap?>(null)
    var prevBgAlpha by mutableFloatStateOf(0f)

    val sprites = mutableStateMapOf<Int, Sprite>()

    var speaker by mutableStateOf("")
    var text by mutableStateOf("")
    var visibleChars by mutableIntStateOf(0)
    var textBoxVisible by mutableStateOf(true)
    var waitingForClick by mutableStateOf(false)

    var skipMode by mutableStateOf(false)
    var autoMode by mutableStateOf(false)
    var holdFastForward by mutableStateOf(false)

    var shakeX by mutableFloatStateOf(0f)
    var shakeY by mutableFloatStateOf(0f)
    var screenFlashAlpha by mutableFloatStateOf(0f)

    var choices by mutableStateOf<List<Choice>>(emptyList())
    val backlog = mutableStateListOf<BacklogLine>()

    var currentScript by mutableStateOf("")
    var status by mutableStateOf("")
    var finished by mutableStateOf(false)

    fun pushBacklog(speakerName: String, line: String, voice: String) {
        backlog.add(BacklogLine(speakerName, line, voice))
        while (backlog.size > 400) backlog.removeAt(0)
    }

    fun clearVisuals() {
        sprites.clear()
        bgImage = null
        prevBgImage = null
        text = ""
        speaker = ""
        visibleChars = 0
    }
}
