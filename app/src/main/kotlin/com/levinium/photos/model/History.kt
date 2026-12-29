package com.levinium.photos.model

/**
 * Unlimited undo/redo over immutable op lists. Each entry is a whole document state, which
 * is cheap because ops are small immutable values shared between states.
 */
class History(initial: List<Op> = emptyList()) {
    private val list = mutableListOf(initial)

    /** Every document state, oldest first, and the position of the current one. */
    val states: List<List<Op>> get() = list
    var index = 0
        private set

    val current: List<Op> get() = list[index]
    val canUndo get() = index > 0
    val canRedo get() = index < states.lastIndex
    val isEdited get() = current.isNotEmpty()

    /** The document when the open tool was opened, and its position then: what Cancel goes back to. */
    private var toolState = initial
    private var toolIndex = 0

    /** [toolIndex] while that state is still in the list; undoing past it and editing replaces it. */
    val toolStart: Int? get() = toolIndex.takeIf { list.getOrNull(it) == toolState }

    /** A tool opens: Cancel returns to here. */
    fun beginTool() {
        toolState = current
        toolIndex = index
    }

    /**
     * Goes back to how things were when the tool opened. The steps made since stay ahead, so redo
     * brings them back; if the starting state is no longer in the list it is added as a new step.
     */
    fun cancelTool(): List<Op> {
        val start = toolStart
        if (start != null) index = start else push(toolState)
        return current
    }

    fun push(next: List<Op>) {
        if (next == current) return
        while (list.lastIndex > index) list.removeAt(list.lastIndex)
        list.add(next)
        index++
    }

    fun undo(): List<Op> {
        if (canUndo) index--
        return current
    }

    fun redo(): List<Op> {
        if (canRedo) index++
        return current
    }

    /** Goes straight to state [target], as many steps back or forward as that is. */
    fun jumpTo(target: Int): List<Op> {
        require(target in list.indices)
        index = target
        return current
    }

    companion object {
        /** Rebuilds a history from what [states], [index] and [toolStart] reported. */
        fun restore(states: List<List<Op>>, index: Int, toolStart: Int? = null): History {
            require(states.isNotEmpty() && index in states.indices)
            return History(states.first()).also {
                it.list.addAll(states.drop(1))
                it.index = toolStart?.takeIf(states.indices::contains) ?: index
                it.beginTool()
                it.index = index
            }
        }
    }
}
