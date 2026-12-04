package com.furgo.launcher.core.state.layout

/** What a slot holds (REQ-CORE-020). Text fields must not be blank. */
sealed interface SlotContent {
    data class AppShortcut(val packageName: String, val activity: String) : SlotContent
    data class PublishedShortcut(val packageName: String, val shortcutId: String) : SlotContent
    data class LauncherAction(val actionId: String) : SlotContent

    /** [areaId] is opaque and owned by the widget domain (T-140). */
    data class WidgetArea(val areaId: String) : SlotContent
}

fun SlotContent.isValid(): Boolean = when (this) {
    is SlotContent.AppShortcut -> packageName.isNotBlank() && activity.isNotBlank()
    is SlotContent.PublishedShortcut -> packageName.isNotBlank() && shortcutId.isNotBlank()
    is SlotContent.LauncherAction -> actionId.isNotBlank()
    is SlotContent.WidgetArea -> areaId.isNotBlank()
}

/** One slot per cell; a cell holds at most one slot, so slots never overlap. */
data class HomePage(val slots: Map<CellId, SlotContent> = emptyMap())

sealed interface LayoutError {
    data class UnknownPage(val index: Int) : LayoutError
    data class UnknownCell(val cell: CellId) : LayoutError
    data class CellOccupied(val cell: CellId) : LayoutError
    data class CellEmpty(val cell: CellId) : LayoutError
    data class InvalidContent(val content: SlotContent) : LayoutError
    data object SameCell : LayoutError
    data object PageLimitReached : LayoutError
    data object LastPage : LayoutError
    data object InvalidLayout : LayoutError
}

sealed interface LayoutResult<out T> {
    data class Ok<T>(val value: T) : LayoutResult<T>
    data class Err(val error: LayoutError) : LayoutResult<Nothing>
}

sealed interface LayoutOp {
    data class Add(val page: Int, val cell: CellId, val content: SlotContent) : LayoutOp
    data class Replace(val page: Int, val cell: CellId, val content: SlotContent) : LayoutOp
    data class Remove(val page: Int, val cell: CellId) : LayoutOp

    /** Moves the slot at [from] to [to]; when [to] holds a slot the two swap. */
    data class Reorder(val page: Int, val from: CellId, val to: CellId) : LayoutOp
    data object AddPage : LayoutOp
    data class RemovePage(val page: Int) : LayoutOp
    data class SetDriverSide(val side: DriverSide) : LayoutOp
}

/** Home layout: 1 to [MAX_PAGES] pages over one template (REQ-CORE-007). */
data class HomeLayout(
    val template: LayoutTemplate,
    val driverSide: DriverSide,
    val pages: List<HomePage>,
) {
    /** Cell rects for the current driver side. */
    fun placements(): List<TemplateCell> = template.placements(driverSide)

    /** Null when the layout is sound; an error value otherwise. Never throws. */
    fun validate(): LayoutError? {
        if (pages.size !in 1..MAX_PAGES || !template.isConsistent()) return LayoutError.InvalidLayout
        for (page in pages) {
            for ((cell, content) in page.slots) {
                if (!template.contains(cell)) return LayoutError.UnknownCell(cell)
                if (!content.isValid()) return LayoutError.InvalidContent(content)
            }
        }
        return null
    }

    /** Applies one operation to a copy. Visibility is module-wide; callers outside [EditSession] must not use it (REQ-CORE-021). */
    internal fun reduce(op: LayoutOp): LayoutResult<HomeLayout> = when (op) {
        is LayoutOp.Add -> edit(op.page) { p ->
            val bad = cellError(op.cell) ?: contentError(op.content)
            when {
                bad != null -> fail(bad)
                op.cell in p.slots -> fail(LayoutError.CellOccupied(op.cell))
                else -> LayoutResult.Ok(p.copy(slots = p.slots + (op.cell to op.content)))
            }
        }
        is LayoutOp.Replace -> edit(op.page) { p ->
            val bad = cellError(op.cell) ?: contentError(op.content)
            when {
                bad != null -> fail(bad)
                op.cell !in p.slots -> fail(LayoutError.CellEmpty(op.cell))
                else -> LayoutResult.Ok(p.copy(slots = p.slots + (op.cell to op.content)))
            }
        }
        is LayoutOp.Remove -> edit(op.page) { p ->
            val bad = cellError(op.cell)
            when {
                bad != null -> fail(bad)
                op.cell !in p.slots -> fail(LayoutError.CellEmpty(op.cell))
                else -> LayoutResult.Ok(p.copy(slots = p.slots - op.cell))
            }
        }
        is LayoutOp.Reorder -> edit(op.page) { p ->
            val bad = cellError(op.from) ?: cellError(op.to)
            val moving = p.slots[op.from]
            val displaced = p.slots[op.to]
            when {
                bad != null -> fail(bad)
                op.from == op.to -> fail(LayoutError.SameCell)
                moving == null -> fail(LayoutError.CellEmpty(op.from))
                else -> {
                    val moved = p.slots - op.from - op.to + (op.to to moving)
                    LayoutResult.Ok(p.copy(slots = if (displaced == null) moved else moved + (op.from to displaced)))
                }
            }
        }
        LayoutOp.AddPage ->
            if (pages.size >= MAX_PAGES) fail(LayoutError.PageLimitReached) else LayoutResult.Ok(copy(pages = pages + HomePage()))
        is LayoutOp.RemovePage -> when {
            op.page !in pages.indices -> fail(LayoutError.UnknownPage(op.page))
            pages.size == 1 -> fail(LayoutError.LastPage)
            else -> LayoutResult.Ok(copy(pages = pages.filterIndexed { i, _ -> i != op.page }))
        }
        is LayoutOp.SetDriverSide -> LayoutResult.Ok(copy(driverSide = op.side))
    }

    private fun fail(error: LayoutError): LayoutResult.Err = LayoutResult.Err(error)

    private fun cellError(cell: CellId): LayoutError? =
        if (template.contains(cell)) null else LayoutError.UnknownCell(cell)

    private fun contentError(content: SlotContent): LayoutError? =
        if (content.isValid()) null else LayoutError.InvalidContent(content)

    private fun edit(index: Int, change: (HomePage) -> LayoutResult<HomePage>): LayoutResult<HomeLayout> {
        val page = pages.getOrNull(index) ?: return fail(LayoutError.UnknownPage(index))
        return when (val r = change(page)) {
            is LayoutResult.Err -> r
            is LayoutResult.Ok -> LayoutResult.Ok(copy(pages = pages.mapIndexed { i, p -> if (i == index) r.value else p }))
        }
    }

    companion object {
        /** Proposed limit (shell spec open question 4); one place to change. */
        const val MAX_PAGES = 3

        fun empty(template: LayoutTemplate, driverSide: DriverSide = DriverSide.LEFT) =
            HomeLayout(template, driverSide, listOf(HomePage()))
    }
}

/**
 * An edit session over an immutable layout (REQ-CORE-020). [apply] returns a new session, so a
 * failed operation leaves the old one usable.
 */
data class EditSession(val original: HomeLayout, val working: HomeLayout) {
    fun apply(op: LayoutOp): LayoutResult<EditSession> =
        when (val r = working.reduce(op)) {
            is LayoutResult.Ok -> LayoutResult.Ok(copy(working = r.value))
            is LayoutResult.Err -> r
        }

    /** The exact layout that existed at [begin]. */
    fun cancel(): HomeLayout = original

    fun commit(): HomeLayout = working

    companion object {
        fun begin(layout: HomeLayout): EditSession = EditSession(layout, layout)
    }
}
