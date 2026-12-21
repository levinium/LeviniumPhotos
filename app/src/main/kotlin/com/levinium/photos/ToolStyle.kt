package com.levinium.photos

import android.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.levinium.photos.model.BubbleKind

/**
 * How the next mark is drawn, where that differs by tool. Bubbles keep their own colour, black by
 * default (a red outline read as a warning), and start with a soft shadow and no outline. Text
 * starts on Auto: black or white, whichever reads over the photo where it goes, until a colour is
 * picked.
 */
class ToolStyle {
    private var mark by mutableIntStateOf(PALETTE[0])
    private var bubble by mutableIntStateOf(Color.BLACK)
    private var text by mutableIntStateOf(Color.BLACK)
    var textAuto by mutableStateOf(true)
    var textOutline by mutableStateOf(false)
    var bubbleOutline by mutableStateOf(false)
    var bubbleShadow by mutableStateOf(true)
    var bubbleKind by mutableStateOf(BubbleKind.SPEECH)

    fun color(tool: Tool): Int = when (tool) {
        Tool.BUBBLE -> bubble
        Tool.TEXT -> text
        else -> mark
    }

    fun setColor(tool: Tool, color: Int) {
        when (tool) {
            Tool.BUBBLE -> bubble = color
            Tool.TEXT -> {
                text = color
                textAuto = false
            }
            else -> mark = color
        }
    }
}
