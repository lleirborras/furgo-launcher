package com.furgo.launcher.ui.home

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import com.furgo.launcher.R
import com.furgo.launcher.core.signals.units.format.LocaleNumberFormat
import com.furgo.launcher.core.state.apps.AppCatalog
import com.furgo.launcher.core.state.apps.PackageEntry
import com.furgo.launcher.core.state.dock.DockCompositionRules
import com.furgo.launcher.core.state.format.ClockFormat
import com.furgo.launcher.core.state.format.HourCycle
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
    private lateinit var icons: IconCache

    private var template: LayoutTemplate? = null
    private var windowWidthDp = 0
    private var started = false
    private var clockView: TextView? = null
    private var muteView: TextView? = null
    private var dock: FrameLayout? = null
    private var drawer: FrameLayout? = null
    private var root: FrameLayout? = null
    private var audioObserver: AutoCloseable? = null
    private val cellViews = mutableListOf<View>()
    private var apps: List<PackageEntry> = emptyList()
    private var page = 0

    private val clockTick = object : Runnable {
        override fun run() {
            updateClock()
            main.postDelayed(this, ClockTicks.millisToNextMinute(System.currentTimeMillis()))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        views = HomeViews(this)
        icons = IconCache(this, views.px(HomeTokens.ICON_DP))
        catalog = AppCatalog(AndroidPackageCatalog(this), Locale.getDefault())
        val frame = FrameLayout(this).apply { setBackgroundColor(HomeTokens.BG) }
        root = frame
        setContentView(frame)
        HomePlatform.enterImmersive(this)
        val size = HomePlatform.windowSizeDp(this)
        val selection = if (HomeSupport.supportedWidth(size.width)) {
            LayoutTemplates.forWindow(size.width, size.height)
        } else {
            null
        }
        if (selection is TemplateSelection.Selected) {
            template = selection.template
            windowWidthDp = size.width
            buildHome(frame, selection.template)
        } else {
            frame.addView(
                views.text(getString(R.string.home_unsupported), HomeTokens.TYPE_HEADLINE_SP, HomeTokens.TEXT_PRIMARY),
                FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT),
            )
        }
    }

    private fun buildHome(frame: FrameLayout, t: LayoutTemplate) {
        val clock = views.text("", HomeTokens.TYPE_DISPLAY_SP, HomeTokens.TEXT_PRIMARY, Gravity.CENTER_VERTICAL)
        clockView = clock
        // The clock sits at the start of the strip; the strip's final content layout is open design.
        views.place(clock, HomeGrid.MARGIN, 0, t.window.width - 2 * HomeGrid.MARGIN, HomeGrid.STRIP_HEIGHT, frame)

        // Left-hand drive (REQ-CORE-008 setting not built yet); right-hand drive uses placements(DriverSide.RIGHT).
        t.placements(DriverSide.LEFT).forEach { cell ->
            val panel = views.panel(HomeTokens.SURFACE_1)
            val label = if (cell.id.zone == HomeZone.CENTRE) {
                getString(R.string.home_no_app)
            } else {
                when (CellRoles.of(cell.id, t.key.regime)) {
                    CellRole.NOW_PLAYING -> getString(R.string.cell_now_playing)
                    CellRole.VEHICLE -> getString(R.string.cell_vehicle)
                    CellRole.EMPTY -> null
                }
            }
            // Non-interactive named placeholders: no widget is hosted yet and "+" belongs to edit mode only.
            label?.let {
                panel.addView(
                    views.text(it, HomeTokens.TYPE_BODY_SP, HomeTokens.TEXT_TERTIARY),
                    FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT),
                )
            }
            cellViews += panel
            views.place(panel, cell.rect, frame)
        }

        val bar = views.panel(HomeTokens.SURFACE_1)
        dock = bar
        views.place(bar, t.dockBar, frame)
        renderDock()
    }

    override fun onStart() {
        super.onStart()
        started = true
        clockView?.let { main.post(clockTick) }
        updateMute()
        if (template == null) return
        audioObserver = HomePlatform.observeAudio(this) { updateMute() }
        catalog.start()
        worker.execute {
            catalog.refresh()
            val visible = catalog.visible().filter { it.packageName != packageName }
            main.post {
                if (!started) return@post
                apps = visible
                renderDock()
                if (drawer != null) renderDrawer()
            }
        }
    }

    override fun onStop() {
        started = false
        main.removeCallbacks(clockTick)
        audioObserver?.close()
        audioObserver = null
        catalog.stop()
        super.onStop()
    }

    override fun onDestroy() {
        worker.shutdownNow()
        icons.shutdown()
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) HomePlatform.enterImmersive(this)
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

    private fun muteLabel(): String = getString(if (HomePlatform.isMuted(this)) R.string.dock_unmute else R.string.dock_mute)

    private fun updateMute() {
        muteView?.let { views.setLabel(it, muteLabel()) }
    }

    private fun renderDock() {
        val bar = dock ?: return
        val t = template ?: return
        bar.removeAllViews()
        muteView = null
        val shown = minOf(DockCompositionRules.capacity(windowWidthDp, HomeTokens.TARGET_DP), DockCompositionRules.MAX_SHOWN_LINKS)
        val linkPackages = PinnedApps.firstN(apps, shown, packageName)
        val composition = DockCompositionRules.compose(
            widthDp = windowWidthDp,
            targetDp = HomeTokens.TARGET_DP,
            pinnedApps = linkPackages,
            recentApp = null,
            pageCount = 1,
            voiceResolves = false,
        )
        val byPackage = apps.associateBy { it.packageName }
        val names = DockNodes.Names(
            getString(R.string.dock_apps),
            muteLabel(),
            getString(R.string.dock_quick_settings),
        )
        val nodes = DockNodes.place(t.dockBar.width, composition, byPackage.mapValues { it.value.label }, names)
        nodes.forEach { node ->
            val view = when (node.kind) {
                NodeKind.QUICK_LINK -> {
                    val entry = byPackage.getValue(node.key!!)
                    val (frame, image) = views.iconButton(node.name) { HomePlatform.launchPackage(this, entry.packageName) }
                    icons.bind(image, entry.packageName, entry.activity)
                    frame
                }
                NodeKind.MUTE -> views.button(node.name, HomeTokens.TYPE_HEADLINE_SP, HomeTokens.SURFACE_2) {
                    HomePlatform.toggleMute(this)
                    updateMute()
                }.also { muteView = it }
                // Provisional v0 stand-in: opens system Settings. There is no driving state source yet, so
                // everything behaves as parked; the real Quick settings panel (REQ-UX-108) is a later task.
                NodeKind.QUICK_SETTINGS -> views.button(node.name, HomeTokens.TYPE_HEADLINE_SP, HomeTokens.SURFACE_2, lines = 2) {
                    HomePlatform.openSettings(this)
                }
                NodeKind.APPS -> views.button(node.name, HomeTokens.TYPE_HEADLINE_SP, HomeTokens.SURFACE_2) {
                    if (drawer == null) openDrawer() else closeDrawer()
                }
                else -> null
            }
            view?.let { views.place(it, node.rect, bar) }
        }
    }

    private fun openDrawer() {
        val frame = root ?: return
        val zone = template?.mainZone ?: return
        // Not clickable and unnamed: it is a container, not a node; the controls inside are the nodes.
        val panel = views.panel(HomeTokens.SURFACE_2)
        drawer = panel
        cellViews.forEach { it.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }
        views.place(panel, zone, frame)
        page = 0
        renderDrawer()
    }

    private fun closeDrawer() {
        val panel = drawer ?: return
        root?.removeView(panel)
        drawer = null
        cellViews.forEach { it.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO }
    }

    private fun renderDrawer() {
        val panel = drawer ?: return
        val zone = template?.mainZone ?: return
        panel.removeAllViews()
        val grid = DrawerPaging.grid(zone.width, zone.height)
        val pages = DrawerPaging.pageCount(apps.size, grid.pageSize)
        page = DrawerPaging.clampPage(page, apps.size, grid.pageSize)
        val shown = DrawerPaging.slice(apps, page, grid.pageSize)
        val nodes = DrawerPaging.nodes(
            zone.width, zone.height, shown.map { it.label.ifBlank { it.packageName } },
            getString(R.string.drawer_previous), getString(R.string.drawer_next),
        )
        nodes.forEach { node ->
            when (node.kind) {
                NodeKind.DRAWER_TILE -> {
                    val entry = shown[node.key!!.toInt()]
                    val (tile, image) = views.tile(node.name) {
                        closeDrawer()
                        HomePlatform.launchActivity(this, entry.packageName, entry.activity)
                    }
                    icons.bind(image, entry.packageName, entry.activity)
                    views.place(tile, node.rect, panel)
                }
                NodeKind.DRAWER_PREVIOUS -> navButton(panel, node.rect, node.name, R.string.drawer_previous_glyph, page > 0) {
                    page--
                    renderDrawer()
                }
                NodeKind.DRAWER_NEXT -> navButton(panel, node.rect, node.name, R.string.drawer_next_glyph, page < pages - 1) {
                    page++
                    renderDrawer()
                }
                else -> Unit
            }
        }
        views.place(
            views.text(getString(R.string.drawer_page_of, pageNumber(page + 1), pageNumber(pages)), HomeTokens.TYPE_BODY_SP, HomeTokens.TEXT_SECONDARY),
            DrawerPaging.counterRect(zone.width, zone.height), panel,
        )
    }

    private fun pageNumber(n: Int): String = LocaleNumberFormat.format(n.toDouble(), 0, Locale.getDefault())

    private fun navButton(
        panel: FrameLayout,
        rect: com.furgo.launcher.core.state.geometry.DpRect,
        name: String,
        glyph: Int,
        enabled: Boolean,
        onClick: () -> Unit,
    ) {
        val button = views.button(getString(glyph), HomeTokens.TYPE_DISPLAY_SP, HomeTokens.SURFACE_1, onClick = onClick)
        button.contentDescription = name
        button.isEnabled = enabled
        button.alpha = if (enabled) 1f else DISABLED_ALPHA
        views.place(button, rect, panel)
    }

    private companion object {
        const val DISABLED_ALPHA = 0.4f
    }
}
