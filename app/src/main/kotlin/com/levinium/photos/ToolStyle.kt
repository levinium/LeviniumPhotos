package com.levinium.photos

import android.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.levinium.photos.model.BubbleKind

/**
 * How the next mark is drawn, where that differs by tool. Bubbles keep their own colour, black by
 * default (a red outline read as a warning), and start with a soft shadow and no outline.
 */
class ToolStyle {
    private var mark by mutableIntStateOf(PALETTE[0])
    private var bubble by mutableIntStateOf(Color.BLACK)
    var bubbleOutline by mutableStateOf(false)
    var bubbleShadow by mutableStateOf(true)
    var bubbleKind by mutableStateOf(BubbleKind.SPEECH)

    fun color(tool: Tool): Int = if (tool == Tool.BUBBLE) bubble else mark

    fun setColor(tool: Tool, color: Int) {
        if (tool == Tool.BUBBLE) bubble = color else mark = color
    }
}
