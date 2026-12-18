package nodomain.freeyourgadget.gadgetbridge.activities.watchfaces

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.core.widget.doAfterTextChanged
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.tabs.TabLayout
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.activities.AbstractGBActivity
import nodomain.freeyourgadget.gadgetbridge.activities.appmanager.AppManagerActivity
import nodomain.freeyourgadget.gadgetbridge.devices.xiaomi.MiBand11CnWatchfaces
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.model.DeviceType
import org.json.JSONArray
import org.slf4j.LoggerFactory
import java.io.IOException

class WatchFacesActivity : AbstractGBActivity() {
    private data class Face(val id: String, val name: String, val collection: String, val preview: String, val metrics: List<String>)

    private val prefs by lazy { getSharedPreferences("band_11_cn_faces", MODE_PRIVATE) }
    private val favourites by lazy { prefs.getStringSet("favourites", emptySet()).orEmpty().toMutableSet() }
    private val recent by lazy { prefs.getString("recent", "").orEmpty().split(",").filter(String::isNotEmpty).toMutableList() }
    private lateinit var faces: List<Face>
    private lateinit var root: LinearLayout
    private lateinit var manageButton: MaterialButton
    private lateinit var bandStatus: TextView
    private var gridState: android.os.Parcelable? = null
    private var selectedId: String? = null
    private var filterPosition = 0
    private var searchTerm = ""
    private var alphabetical = false
    private var refreshActiveFilter: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        faces = loadCatalog()
        filterPosition = savedInstanceState?.getInt("filter") ?: 0
        searchTerm = savedInstanceState?.getString("search").orEmpty()
        alphabetical = savedInstanceState?.getBoolean("alphabetical") ?: false
        @Suppress("DEPRECATION")
        gridState = savedInstanceState?.getParcelable("grid")
        val restoredFace = faces.find { it.id == savedInstanceState?.getString("face") }
        if (restoredFace != null) showDetails(restoredFace, record = false) else showGallery()
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (selectedId != null) showGallery() else finish()
            }
        })
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }

    private val deviceReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (selectedId == null) updateBandAction()
        }
    }

    override fun onStart() {
        super.onStart()
        LocalBroadcastManager.getInstance(this).registerReceiver(deviceReceiver, IntentFilter(GBDevice.ACTION_DEVICE_CHANGED))
        if (selectedId == null) updateBandAction()
    }

    override fun onStop() {
        LocalBroadcastManager.getInstance(this).unregisterReceiver(deviceReceiver)
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("face", selectedId)
        outState.putInt("filter", filterPosition)
        outState.putString("search", searchTerm)
        outState.putBoolean("alphabetical", alphabetical)
        outState.putParcelable("grid", root.findViewById<RecyclerView>(R.id.watch_face_grid)?.layoutManager?.onSaveInstanceState() ?: gridState)
    }

    private fun loadCatalog(): List<Face> = try {
        val entries = assets.open("watchfaces/catalog.json").bufferedReader().use { JSONArray(it.readText()) }
        (0 until entries.length()).map { index ->
            val item = entries.getJSONObject(index)
            require(item.getString("target") == "xiaomi-smart-band-11-cn")
            require(item.getString("status") == "preview-only" && item.isNull("package"))
            val metrics = item.getJSONArray("metrics")
            Face(item.getString("id"), item.getString("name"), item.getString("collection"),
                item.getString("preview"), List(metrics.length()) { metrics.getString(it) })
        }
    } catch (e: Exception) {
        LoggerFactory.getLogger(javaClass).error("Cannot load the CN watch face catalog", e)
        emptyList()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + .5f).toInt()

    private fun text(value: CharSequence): TextView = TextView(this).apply {
        text = value
        setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium)
    }

    private fun button(@StringRes label: Int, action: () -> Unit): MaterialButton = MaterialButton(this, null,
        com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
        setText(label)
        minHeight = dp(48)
        setOnClickListener { action() }
    }

    private fun setupPage(@StringRes title: Int) {
        setTitle(title)
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        setContentView(root)
    }

    private fun showGallery() {
        selectedId = null
        setupPage(R.string.watch_faces_title)
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(4))
        }
        root.addView(top)
        top.addView(text(getString(R.string.watch_faces_target)).apply {
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleLarge)
        })

        val manage = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        manageButton = button(R.string.watch_faces_manage) { openInstalled() }
        bandStatus = text("").apply { setPadding(dp(12), 0, 0, 0) }
        manage.addView(manageButton)
        manage.addView(bandStatus, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(manage)
        updateBandAction()

        val searchLayout = TextInputLayout(this).apply { hint = getString(R.string.watch_faces_search) }
        val search = TextInputEditText(searchLayout.context).apply {
            setSingleLine()
            setText(searchTerm)
        }
        searchLayout.addView(search, LinearLayout.LayoutParams(-1, -2))
        top.addView(searchLayout)

        val categories = listOf(R.string.watch_faces_all, R.string.watch_faces_dark, R.string.watch_faces_white,
            R.string.watch_faces_fitness, R.string.watch_faces_favourites, R.string.watch_faces_recent)
        val picker = TabLayout(this).apply {
            tabMode = TabLayout.MODE_SCROLLABLE
            tabGravity = TabLayout.GRAVITY_START
            categories.forEachIndexed { index, label -> addTab(newTab().setText(label), index == filterPosition) }
        }
        top.addView(picker, LinearLayout.LayoutParams(-1, -2))
        val sort = button(if (alphabetical) R.string.watch_faces_sort_name else R.string.watch_faces_sort_collection) {}
        top.addView(sort, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.END })

        val empty = text("").apply { setPadding(dp(20),dp(16),dp(20),dp(16)) }
        root.addView(empty)

        val spanCount = (resources.configuration.screenWidthDp / 140).coerceIn(2, 5)
        val recycler = RecyclerView(this).apply {
            id = R.id.watch_face_grid
            layoutManager = GridLayoutManager(this@WatchFacesActivity, spanCount)
            setPadding(dp(11), dp(2), dp(11), dp(12))
            clipToPadding = false
        }
        val adapter = FaceAdapter { face ->
            gridState = recycler.layoutManager?.onSaveInstanceState()
            showDetails(face)
        }
        recycler.adapter = adapter
        root.addView(recycler, LinearLayout.LayoutParams(-1, 0, 1f))

        fun refresh() {
            val category = listOf("", "dark", "white", "fitness").getOrNull(filterPosition)
            val matching = faces.filter { face ->
                face.name.contains(searchTerm.trim(), ignoreCase = true) && when (filterPosition) {
                    0 -> true
                    4 -> face.id in favourites
                    5 -> face.id in recent
                    else -> face.collection == category
                }
            }
            adapter.submitList(when {
                alphabetical -> matching.sortedBy { it.name }
                filterPosition == 5 -> matching.sortedBy { recent.indexOf(it.id) }
                else -> matching
            })
            empty.setText(if (faces.isEmpty()) R.string.watch_faces_catalog_error else R.string.watch_faces_no_results)
            empty.visibility = if (matching.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
        }

        sort.setOnClickListener {
            alphabetical = !alphabetical
            sort.setText(if (alphabetical) R.string.watch_faces_sort_name else R.string.watch_faces_sort_collection)
            refresh()
        }
        search.doAfterTextChanged {
            searchTerm = it.toString()
            refresh()
        }
        picker.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                filterPosition = tab.position
                refresh()
            }
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })
        refreshActiveFilter = ::refresh
        refresh()
        recycler.layoutManager?.onRestoreInstanceState(gridState)
        gridState = null
    }

    private fun pairedBands(): List<GBDevice> {
        val requested = intent.getStringExtra(GBDevice.EXTRA_DEVICE)
        return GBApplication.app().deviceManager.devices.filter {
            it.type == DeviceType.MIBAND11 && (requested == null || it.address == requested)
        }
    }

    private fun updateBandAction() {
        val bands = pairedBands()
        val manageable = bands.any(MiBand11CnWatchfaces::canManage)
        val reconnectable = !manageable && bands.any { !it.isConnected && !it.isConnecting }
        manageButton.isEnabled = manageable || reconnectable
        manageButton.setText(if (reconnectable) R.string.watch_faces_reconnect else R.string.watch_faces_manage)
        bandStatus.setText(when {
            manageable -> R.string.watch_faces_cn_detected
            bands.isEmpty() -> R.string.watch_faces_pair_cn
            reconnectable -> R.string.watch_faces_disconnected
            bands.any { !it.isInitialized } -> R.string.watch_faces_connecting
            else -> R.string.watch_faces_cn_unconfirmed
        })
    }

    private fun openInstalled() {
        val bands = pairedBands()
        val connected = bands.filter(MiBand11CnWatchfaces::canManage)
        fun open(band: GBDevice) {
            startActivity(Intent(this, AppManagerActivity::class.java)
                .putExtra(GBDevice.EXTRA_DEVICE, band)
                .putExtra(AppManagerActivity.EXTRA_OPEN_WATCHFACES, true))
        }
        when {
            connected.size == 1 -> open(connected.first())
            connected.size > 1 -> com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.watch_faces_manage)
                .setItems(connected.map { it.aliasOrName }.toTypedArray()) { _, i -> open(connected[i]) }.show()
            else -> {
                val disconnected = bands.filter { !it.isConnected && !it.isConnecting }
                fun connect(band: GBDevice) { GBApplication.deviceService(band).connect() }
                when (disconnected.size) {
                    0 -> Unit
                    1 -> connect(disconnected.first())
                    else -> com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.watch_faces_reconnect)
                        .setItems(disconnected.map { it.aliasOrName }.toTypedArray()) { _, i -> connect(disconnected[i]) }.show()
                }
            }
        }
    }

    private fun showDetails(face: Face, record: Boolean = true) {
        selectedId = face.id
        refreshActiveFilter = null
        if (record) {
            recent.remove(face.id)
            recent.add(0, face.id)
            prefs.edit().putString("recent", recent.joinToString(",")).apply()
        }
        setTitle(face.name)
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this)
        root.addView(scroll, LinearLayout.LayoutParams(-1, -1))
        val detail = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(20))
        }
        scroll.addView(detail)
        detail.addView(preview(face, full = true), LinearLayout.LayoutParams(-1, dp(360)))
        detail.addView(button(R.string.zenpulse_expand_preview) { showFullscreenPreview(face) })
        detail.addView(text(collectionName(face.collection)).apply { setPadding(0, dp(16), 0, dp(5)) })
        detail.addView(text(getString(R.string.watch_faces_target)))
        detail.addView(text(getString(R.string.watch_faces_preview_explanation)).apply { setPadding(0, dp(10), 0, dp(8)) })
        val metrics = face.metrics.map { metric ->
            getString(when (metric) {
                "time" -> R.string.watch_faces_metric_time
                "steps" -> R.string.watch_faces_metric_steps
                "calories" -> R.string.watch_faces_metric_calories
                "heart" -> R.string.watch_faces_metric_heart
                "oxygen" -> R.string.watch_faces_metric_oxygen
                "distance" -> R.string.watch_faces_metric_distance
                else -> R.string.watch_faces_metric_battery
            })
        }
        detail.addView(text(getString(R.string.watch_faces_preview_fields, metrics.joinToString(", "))))
        if (face.collection == "white") detail.addView(text(getString(R.string.watch_faces_white_battery)).apply { setPadding(0, dp(10), 0, 0) })
        val favourite = button(favouriteLabel(face)) {}
        favourite.setOnClickListener {
            toggleFavourite(face)
            favourite.setText(favouriteLabel(face))
        }
        detail.addView(favourite)
        setContentView(root)
    }

    private fun favouriteLabel(face: Face): Int =
        if (face.id in favourites) R.string.watch_faces_unfavourite else R.string.watch_faces_favourite

    private fun showFullscreenPreview(face: Face) {
        val dialog = android.app.Dialog(this, android.R.style.Theme_Material_NoActionBar_Fullscreen)
        dialog.setTitle(face.name)
        val stage = LinearLayout(dialog.context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(android.graphics.Color.BLACK)
            setPadding(dp(20), dp(18), dp(20), dp(18))
        }
        val artwork = preview(face, full = true).apply {
            contentDescription = face.name
            importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }
        stage.addView(artwork, LinearLayout.LayoutParams(-1, 0, 1f))
        stage.addView(button(android.R.string.cancel) { dialog.dismiss() }.apply {
            setTextColor(android.graphics.Color.WHITE)
        })
        dialog.setContentView(stage)
        dialog.show()
        dialog.window?.setLayout(-1, -1)
    }

    private fun toggleFavourite(face: Face) {
        if (!favourites.add(face.id)) favourites.remove(face.id)
        prefs.edit().putStringSet("favourites", favourites.toSet()).apply()
    }

    private fun collectionName(collection: String): String = getString(when (collection) {
        "dark" -> R.string.watch_faces_dark
        "white" -> R.string.watch_faces_white
        else -> R.string.watch_faces_fitness
    })

    private fun preview(face: Face, full: Boolean): ImageView = ImageView(this).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
        importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
        try {
            val options = BitmapFactory.Options().apply { inSampleSize = if (full) 1 else 2 }
            setImageBitmap(assets.open("watchfaces/${face.preview}").use { BitmapFactory.decodeStream(it, null, options) })
        } catch (e: IOException) {
            LoggerFactory.getLogger(javaClass).error("Cannot open watch face preview {}", face.id, e)
        }
    }

    private inner class FaceAdapter(private val select: (Face) -> Unit) :
        androidx.recyclerview.widget.ListAdapter<Face, FaceAdapter.Holder>(object : androidx.recyclerview.widget.DiffUtil.ItemCallback<Face>() {
            override fun areItemsTheSame(old: Face, new: Face): Boolean = old.id == new.id
            override fun areContentsTheSame(old: Face, new: Face): Boolean = old == new
        }) {
        init { stateRestorationPolicy = RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY }

        inner class Holder(val card: MaterialCardView, val column: LinearLayout) : RecyclerView.ViewHolder(card)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val card = MaterialCardView(parent.context).apply {
                layoutParams = RecyclerView.LayoutParams(-1, -2).apply { setMargins(dp(5), dp(6), dp(5), dp(6)) }
                radius = dp(20).toFloat()
            }
            val column = LinearLayout(parent.context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), dp(12), dp(10), dp(3))
            }
            card.addView(column)
            return Holder(card, column)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val face = getItem(position)
            val column = holder.column
            column.removeAllViews()
            column.addView(preview(face, full = false), LinearLayout.LayoutParams(-1, dp(181)))
            column.addView(text(face.name).apply {
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleSmall)
                minLines = 2
                setPadding(dp(2), dp(8), 0, 0)
            })
            column.addView(text(collectionName(face.collection)).apply {
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall)
            })
            column.addView(text(getString(R.string.watch_faces_preview_only)).apply {
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall)
            })
            val favourite = button(favouriteLabel(face)) {}
            favourite.setOnClickListener {
                toggleFavourite(face)
                if (filterPosition == 4) {
                    refreshActiveFilter?.invoke()
                } else {
                    favourite.setText(favouriteLabel(face))
                }
            }
            column.addView(favourite)
            holder.card.setOnClickListener { select(face) }
        }
    }
}
