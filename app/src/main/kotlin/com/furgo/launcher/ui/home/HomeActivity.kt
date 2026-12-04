package com.furgo.launcher.ui.home

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.furgo.launcher.R
import com.furgo.launcher.core.state.apps.AppCatalog
import com.furgo.launcher.core.state.apps.PackageEntry
import com.furgo.launcher.core.state.dock.DockCompositionRules
import com.furgo.launcher.core.state.format.ClockFormat
import com.furgo.launcher.core.state.format.HourCycle
import com.furgo.launcher.core.state.geometry.DpRect
import com.furgo.launcher.core.state.geometry.HomeGrid
import com.furgo.launcher.core.state.layout.DriverSide
import com.furgo.launcher.core.state.layout.HomeZone
import com.furgo.launcher.core.state.layout.LayoutTemplate
import com.furgo.launcher.core.state.layout.LayoutTemplates
import com.furgo.launcher.core.state.layout.TemplateSelection
import com.furgo.launcher.platform.home.HomePlatform
import com.furgo.launcher.platform.packages.AndroidPackageCatalog
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.Executors

/** Home: status strip, widget columns, centre slot and dock laid out from [LayoutTemplates]. */
class HomeActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var views: HomeViews
    private lateinit var catalog: AppCatalog

    private var template: LayoutTemplate? = null
    private var windowWidthDp = 0
    private var clockView: TextView? = null
    private var muteView: TextView? = null
    private var dockRow: LinearLayout? = null
    private var drawer: FrameLayout? = null
    private var apps: List<PackageEntry> = emptyList()
    private var page = 0
    private var root: FrameLayout? = null

    private val clockTick = object : Runnable {
        override fun run() {
            updateClock()
            main.postDelayed(this, ClockTicks.millisToNextMinute(System.currentTimeMillis()))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        views = HomeViews(this)
        catalog = AppCatalog(AndroidPackageCatalog(this), Locale.getDefault())
        val frame = FrameLayout(this).apply { setBackgroundColor(HomeTokens.BG) }
        root = frame
        setContentView(frame)
        HomePlatform.enterImmersive(this)
        val size = HomePlatform.windowSizeDp(this)
        when (val selection = LayoutTemplates.forWindow(size.width, size.height)) {
            is TemplateSelection.Unsupported -> frame.addView(
                views.text(getString(R.string.home_unsupported), HomeTokens.TYPE_HEADLINE_SP, HomeTokens.TEXT_PRIMARY),
                FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT),
            )
            is TemplateSelection.Selected -> {
                template = selection.template
                windowWidthDp = size.width
                buildHome(frame, selection.template)
            }
        }
    }

    private fun buildHome(frame: FrameLayout, t: LayoutTemplate) {
        val clock = views.text("", HomeTokens.TYPE_DISPLAY_SP, HomeTokens.TEXT_PRIMARY, Gravity.CENTER_VERTICAL)
        clockView = clock
        // Clock sits at the start of the strip; the strip's final content layout is open design.
        views.place(clock, HomeGrid.MARGIN, 0, t.window.width - 2 * HomeGrid.MARGIN, HomeGrid.STRIP_HEIGHT, frame)

        t.placements(DriverSide.LEFT).forEach { cell ->
            if (cell.id.zone == HomeZone.CENTRE) {
                val slot = views.panel()
                slot.addView(
                    views.text(getString(R.string.home_choose_app), HomeTokens.TYPE_HEADLINE_SP, HomeTokens.TEXT_SECONDARY),
                    FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT),
                )
                views.place(slot, cell.rect, frame)
            } else {
                val widget = views.panel()
                widget.contentDescription = getString(R.string.home_add_widget)
                widget.addView(
                    views.text("+", HomeTokens.TYPE_DISPLAY_SP, HomeTokens.TEXT_TERTIARY),
                    FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT),
                )
                views.place(widget, cell.rect, frame)
            }
        }

        val dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = views.panelBackground()
        }
        dockRow = dock
        views.place(dock, t.dockBar, frame)
        renderDock()
    }

    override fun onStart() {
        super.onStart()
        clockView?.let { main.post(clockTick) }
        updateMute()
        if (template == null) return
        catalog.start()
        worker.execute {
            catalog.refresh()
            val visible = catalog.visible().filter { it.packageName != packageName }
            main.post {
                if (isDestroyed) return@post
                apps = visible
                renderDock()
                if (drawer != null) renderDrawer()
            }
        }
    }

    override fun onStop() {
        main.removeCallbacks(clockTick)
        catalog.stop()
        super.onStop()
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        closeDrawer()
    }

    @Deprecated("Back closes the drawer; Home itself never finishes.")
    override fun onBackPressed() {
        closeDrawer()
    }

    private fun updateClock() {
        val format = ClockFormat(
            Locale.getDefault(),
            if (HomePlatform.is24Hour(this)) HourCycle.H24 else HourCycle.H12,
        )
        clockView?.text = format.format(System.currentTimeMillis(), ZoneId.systemDefault()).time
    }

    private fun updateMute() {
        muteView?.text = getString(if (HomePlatform.isMuted(this)) R.string.dock_unmute else R.string.dock_mute)
    }

    private fun renderDock() {
        val row = dockRow ?: return
        row.removeAllViews()
        val own = packageName
        val capacity = DockCompositionRules.compose(
            widthDp = windowWidthDp,
            targetDp = HomeTokens.TARGET_DP,
            pinnedApps = emptyList(),
            recentApp = null,
            pageCount = 1,
            voiceResolves = false,
        ).shownLinks
        val linkPackages = PinnedApps.firstN(apps, capacity, own)
        val composition = DockCompositionRules.compose(
            widthDp = windowWidthDp,
            targetDp = HomeTokens.TARGET_DP,
            pinnedApps = linkPackages,
            recentApp = null,
            pageCount = 1,
            voiceResolves = false,
        )
        val gap = views.px(HomeTokens.GAP_DP)
        val pad = views.px((HomeGrid.DOCK_HEIGHT - HomeTokens.TARGET_DP) / 2)
        row.setPadding(pad, pad, pad, pad)

        // Quick links at the start; Mute, Quick settings and Apps at the end (item 12 C positions are provisional).
        composition.items.filterIsInstance<com.furgo.launcher.core.state.dock.DockItem.QuickLink>().forEachIndexed { i, link ->
            val entry = apps.first { it.packageName == link.appId }
            val button = views.iconButton(HomePlatform.icon(this, entry.packageName, entry.activity), entry.label) {
                HomePlatform.launchPackage(this, entry.packageName)
            }
            row.addView(button, dockParams(HomeTokens.TARGET_DP, if (i == 0) 0 else gap))
        }
        row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))

        val mute = views.button(getString(R.string.dock_mute), getString(R.string.dock_mute), HomeTokens.TYPE_BODY_SP) {
            HomePlatform.toggleMute(this)
            updateMute()
        }
        muteView = mute
        updateMute()
        row.addView(mute, dockParams(HomeTokens.DOCK_ITEM_WIDE_DP, gap))
        val settings = views.button(getString(R.string.dock_settings), getString(R.string.dock_settings), HomeTokens.TYPE_BODY_SP) {
            HomePlatform.openSettings(this)
        }
        row.addView(settings, dockParams(HomeTokens.DOCK_ITEM_WIDE_DP, gap))
        val appsButton = views.button(getString(R.string.dock_apps), getString(R.string.dock_apps), HomeTokens.TYPE_BODY_SP) {
            if (drawer == null) openDrawer() else closeDrawer()
        }
        row.addView(appsButton, dockParams(HomeTokens.TARGET_DP, gap))
    }

    private fun dockParams(widthDp: Int, startMarginPx: Int) =
        LinearLayout.LayoutParams(views.px(widthDp), views.px(HomeTokens.TARGET_DP)).apply { marginStart = startMarginPx }

    private fun openDrawer() {
        val frame = root ?: return
        val main = template?.mainZone ?: return
        val panel = FrameLayout(this).apply { background = views.panelBackground(); isClickable = true }
        drawer = panel
        views.place(panel, main, frame)
        page = 0
        renderDrawer()
    }

    private fun closeDrawer() {
        val panel = drawer ?: return
        root?.removeView(panel)
        drawer = null
    }

    private fun renderDrawer() {
        val panel = drawer ?: return
        val zone: DpRect = template?.mainZone ?: return
        panel.removeAllViews()
        val w = zone.width
        val h = zone.height
        val gap = HomeTokens.GAP_DP
        val navW = HomeTokens.TARGET_DP + gap
        val counterH = HomeViews.DRAWER_LABEL_DP
        val gridX = navW
        val gridW = w - 2 * navW
        val gridH = h - counterH
        val tileW = HomeViews.TILE_WIDTH_DP
        val tileH = HomeViews.TILE_HEIGHT_DP
        val size = DrawerPaging.pageSize(gridW, gridH, tileW, tileH, gap)
        val columns = DrawerPaging.columns(gridW, tileW, gap)
        val pages = DrawerPaging.pageCount(apps.size, size)
        page = DrawerPaging.clampPage(page, apps.size, size)
        val used = columns * tileW + (columns - 1) * gap
        val startX = gridX + (gridW - used) / 2

        DrawerPaging.slice(apps, page, size).forEachIndexed { i, entry ->
            val tile = views.tile(HomePlatform.icon(this, entry.packageName, entry.activity), entry.label) {
                closeDrawer()
                HomePlatform.launchActivity(this, entry.packageName, entry.activity)
            }
            views.place(tile, startX + (i % columns) * (tileW + gap), (i / columns) * (tileH + gap), tileW, tileH, panel)
        }

        val prev = views.button("<", getString(R.string.drawer_previous), HomeTokens.TYPE_DISPLAY_SP) {
            page--
            renderDrawer()
        }
        val next = views.button(">", getString(R.string.drawer_next), HomeTokens.TYPE_DISPLAY_SP) {
            page++
            renderDrawer()
        }
        prev.isEnabled = page > 0
        prev.alpha = if (prev.isEnabled) 1f else DISABLED_ALPHA
        next.isEnabled = page < pages - 1
        next.alpha = if (next.isEnabled) 1f else DISABLED_ALPHA
        views.place(prev, 0, 0, HomeTokens.TARGET_DP, gridH, panel)
        views.place(next, w - HomeTokens.TARGET_DP, 0, HomeTokens.TARGET_DP, gridH, panel)
        views.place(
            views.text("${page + 1} ${getString(R.string.drawer_page_of)} $pages", HomeTokens.TYPE_BODY_SP, HomeTokens.TEXT_SECONDARY),
            0, gridH, w, counterH, panel,
        )
    }

    private companion object {
        const val DISABLED_ALPHA = 0.4f
    }
}
