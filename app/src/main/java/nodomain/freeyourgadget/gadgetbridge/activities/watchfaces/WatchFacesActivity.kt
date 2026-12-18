package nodomain.freeyourgadget.gadgetbridge.activities.watchfaces

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.BitmapFactory
import android.os.Bundle
import android.os.SystemClock
import android.util.AtomicFile
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.core.content.FileProvider
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.tabs.TabLayout
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.activities.AbstractGBActivity
import nodomain.freeyourgadget.gadgetbridge.activities.appmanager.AbstractAppManagerFragment
import nodomain.freeyourgadget.gadgetbridge.devices.xiaomi.MiBand11CnWatchfaces
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.impl.GBDeviceApp
import nodomain.freeyourgadget.gadgetbridge.model.DeviceType
import nodomain.freeyourgadget.gadgetbridge.service.devices.xiaomi.services.XiaomiWatchfaceService
import org.json.JSONArray
import org.slf4j.LoggerFactory
import java.io.IOException
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class WatchFacesActivity : AbstractGBActivity() {
    private data class Face(
        val id: String,
        val name: String,
        val collection: String,
        val preview: String,
        val packagePath: String,
        val deviceId: UUID,
        val edited: Boolean = false,
    )

    private enum class FaceStatus(@StringRes val label: Int) {
        AVAILABLE(R.string.watch_faces_install_on_band),
        INSTALLED(R.string.watch_faces_use_face),
        ACTIVE(R.string.watch_faces_active),
    }

    private data class Entry(val face: Face, val status: FaceStatus)

    private lateinit var faces: List<Face>
    private lateinit var root: LinearLayout
    private lateinit var reconnectButton: MaterialButton
    private lateinit var bandStatus: TextView
    private val installed = mutableMapOf<String, Map<UUID, GBDeviceApp>>()
    private val requested = mutableSetOf<String>()
    private var refreshScreen: () -> Unit = {}
    private var openingInstaller = false
    private var lastInstallTap = -2_000L
    private var gridState: android.os.Parcelable? = null
    private var selectedId: String? = null
    private var filterPosition = 0
    private var searchTerm = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        faces = loadCatalog()
        filterPosition = (savedInstanceState?.getInt("filter") ?: 0).coerceIn(0, 4)
        searchTerm = savedInstanceState?.getString("search").orEmpty()
        @Suppress("DEPRECATION")
        gridState = savedInstanceState?.getParcelable("grid")
        val restoredFace = faces.find { it.id == savedInstanceState?.getString("face") }
        if (restoredFace != null) showDetails(restoredFace) else showGallery()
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
            if (intent.action == XiaomiWatchfaceService.ACTION_INSTALL_RESULT) {
                val result = intent.getIntExtra(XiaomiWatchfaceService.EXTRA_INSTALL_RESULT, -1)
                val message = when (result) {
                    0 -> getString(R.string.uploadwatchfaceoperation_complete)
                    -1 -> getString(R.string.uploadwatchfaceoperation_failed)
                    XiaomiWatchfaceService.INSTALL_QUANTITY_LIMIT -> getString(R.string.watch_faces_quantity_limit)
                    else -> getString(R.string.watch_faces_rejected, result)
                }
                Snackbar.make(root, message, Snackbar.LENGTH_LONG).show()
                return
            }
            if (intent.action == AbstractAppManagerFragment.ACTION_REFRESH_APPLIST) {
                val address = intent.getStringExtra(AbstractAppManagerFragment.EXTRA_APP_LIST_DEVICE_ADDRESS) ?: return
                if (address !in requested) return
                @Suppress("DEPRECATION")
                val apps = intent.getParcelableArrayExtra(AbstractAppManagerFragment.EXTRA_APP_LIST)
                    ?.filterIsInstance<GBDeviceApp>() ?: return
                installed[address] = apps.filter { it.type == GBDeviceApp.Type.WATCHFACE }.associateBy(GBDeviceApp::getUUID)
                refreshScreen()
            } else {
                requestFaceLists()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter(GBDevice.ACTION_DEVICE_CHANGED).apply {
            addAction(AbstractAppManagerFragment.ACTION_REFRESH_APPLIST)
            addAction(XiaomiWatchfaceService.ACTION_INSTALL_RESULT)
        }
        LocalBroadcastManager.getInstance(this).registerReceiver(deviceReceiver, filter)
        requested.clear()
        requestFaceLists()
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
        outState.putParcelable("grid", root.findViewById<RecyclerView>(R.id.watch_face_grid)?.layoutManager?.onSaveInstanceState() ?: gridState)
    }

    private fun loadCatalog(): List<Face> = try {
        val entries = assets.open("watchfaces/catalog.json").bufferedReader().use { JSONArray(it.readText()) }
        (0 until entries.length()).map { index ->
            val item = entries.getJSONObject(index)
            require(item.getString("target") == "xiaomi-smart-band-11-cn")
            val id = item.getString("id")
            require(id.matches(Regex("[dwf][0-9]{2}")))
            val facePackage = item.getString("package")
            require(item.getString("status") == "installable" && facePackage == "packages/$id.face")
            Face(id, item.getString("name"), item.getString("collection"),
                item.getString("preview"), facePackage,
                XiaomiWatchfaceService.toWatchfaceUUID(item.getString("deviceId")))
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
            setPadding(dp(16), dp(10), dp(16), dp(4))
        }
        root.addView(top)
        val connection = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        bandStatus = text("").apply { setPadding(0, dp(4), 0, dp(8)) }
        reconnectButton = button(R.string.watch_faces_reconnect, ::reconnectBand)
        connection.addView(bandStatus, LinearLayout.LayoutParams(0, -2, 1f))
        connection.addView(reconnectButton)
        top.addView(connection)

        val searchLayout = TextInputLayout(this).apply { hint = getString(R.string.watch_faces_search) }
        val search = TextInputEditText(searchLayout.context).apply {
            setSingleLine()
            setText(searchTerm)
        }
        searchLayout.addView(search, LinearLayout.LayoutParams(-1, -2))
        top.addView(searchLayout)

        val categories = listOf(R.string.watch_faces_all, R.string.watch_faces_installed_tab,
            R.string.watch_faces_dark, R.string.watch_faces_white, R.string.watch_faces_fitness)
        val picker = TabLayout(this).apply {
            tabMode = TabLayout.MODE_SCROLLABLE
            tabGravity = TabLayout.GRAVITY_START
            categories.forEachIndexed { index, label -> addTab(newTab().setText(label), index == filterPosition) }
        }
        top.addView(picker, LinearLayout.LayoutParams(-1, -2))

        val empty = text("").apply { setPadding(dp(20), dp(16), dp(20), dp(16)) }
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
            updateBandStatus()
            val category = listOf("dark", "white", "fitness").getOrNull(filterPosition - 2)
            val band = pairedBands().firstOrNull(MiBand11CnWatchfaces::canManage)
            val available = if (filterPosition == 1 && band != null) faces + editedFaces(band) else faces
            val matching = available.map { Entry(it, faceStatus(it, band)) }.filter { entry ->
                entry.face.name.contains(searchTerm.trim(), ignoreCase = true) && when (filterPosition) {
                    0 -> true
                    1 -> entry.status != FaceStatus.AVAILABLE
                    else -> entry.face.collection == category
                }
            }
            adapter.submitList(matching)
            empty.setText(when {
                faces.isEmpty() -> R.string.watch_faces_catalog_error
                filterPosition == 1 && band == null -> R.string.watch_faces_need_connection
                filterPosition == 1 && band != null && !installed.containsKey(band.address) -> R.string.watch_faces_installed_loading
                filterPosition == 1 && searchTerm.isBlank() -> R.string.watch_faces_installed_empty
                else -> R.string.watch_faces_no_results
            })
            empty.visibility = if (matching.isEmpty()) View.VISIBLE else View.GONE
        }

        refreshScreen = ::refresh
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

    private fun updateBandStatus() {
        val bands = pairedBands()
        val manageable = bands.any(MiBand11CnWatchfaces::canManage)
        val confirmable = bands.any(MiBand11CnWatchfaces::requiresProductConfirmation)
        val reconnectable = !manageable && !confirmable && bands.any { it.state == GBDevice.State.NOT_CONNECTED }
        reconnectButton.visibility = if (reconnectable) View.VISIBLE else View.GONE
        bandStatus.setText(when {
            manageable -> R.string.watch_faces_cn_detected
            confirmable -> R.string.watch_faces_cn_confirmable
            bands.isEmpty() -> R.string.watch_faces_pair_cn
            reconnectable -> R.string.watch_faces_disconnected
            bands.any { !it.isInitialized } -> R.string.watch_faces_connecting
            else -> R.string.watch_faces_cn_unconfirmed
        })
    }

    private fun reconnectBand() {
        val disconnected = pairedBands().filter { it.state == GBDevice.State.NOT_CONNECTED }
        when (disconnected.size) {
            0 -> showMessage(R.string.watch_faces_need_connection)
            1 -> GBApplication.deviceService(disconnected.first()).connect()
            else -> MaterialAlertDialogBuilder(this)
                .setTitle(R.string.watch_faces_reconnect)
                .setItems(disconnected.map { it.aliasOrName }.toTypedArray()) { _, i ->
                    GBApplication.deviceService(disconnected[i]).connect()
                }.show()
        }
    }

    private fun requestFaceLists() {
        val connected = pairedBands().filter(MiBand11CnWatchfaces::canManage)
        val addresses = connected.map { it.address }.toSet()
        requested.retainAll(addresses)
        installed.keys.retainAll(addresses)
        for (band in connected) {
            if (requested.add(band.address)) GBApplication.deviceService(band).onAppInfoReq()
        }
        refreshScreen()
    }

    private fun faceStatus(face: Face, band: GBDevice?): FaceStatus {
        val app = band?.let { installed[it.address]?.get(face.deviceId) } ?: return FaceStatus.AVAILABLE
        return if (app.isCanBeStarted()) FaceStatus.INSTALLED else FaceStatus.ACTIVE
    }

    private fun editedFaces(band: GBDevice): List<Face> = installed[band.address].orEmpty().keys.mapNotNull { uuid ->
        val id = XiaomiWatchfaceService.toWatchfaceId(uuid)
        val source = StudioFaceEditor.sourceIndex(id)?.let(faces::getOrNull) ?: return@mapNotNull null
        source.copy(id = id, name = getString(R.string.studio_edited_name, source.name),
            deviceId = uuid, edited = true)
    }

    private fun useStudioFace(face: Face) {
        if (openingInstaller || SystemClock.elapsedRealtime() - lastInstallTap < 2_000L) return
        val opened = selectFaceBand(R.string.watch_faces_install_on_band) { band ->
            if (openingInstaller) return@selectFaceBand
            when (faceStatus(face, band)) {
                FaceStatus.ACTIVE -> return@selectFaceBand
                FaceStatus.INSTALLED -> {
                    GBApplication.deviceService(band).onAppStart(face.deviceId, true)
                    return@selectFaceBand
                }
                FaceStatus.AVAILABLE -> if (face.edited) return@selectFaceBand
            }
            if (band.isBusy) {
                showMessage(R.string.watch_faces_band_busy)
                return@selectFaceBand
            }
            openingInstaller = true
            lifecycleScope.launch {
                try {
                    val file = withContext(Dispatchers.IO) { copyFacePackage(face) }
                    val target = pairedBands().firstOrNull { it.address == band.address }
                    if (target == null || !MiBand11CnWatchfaces.canManage(target)) {
                        showMessage(R.string.watch_faces_need_connection)
                        return@launch
                    }
                    val uri = FileProvider.getUriForFile(
                        this@WatchFacesActivity, "$packageName.screenshot_provider", file,
                    )
                    if (target.isBusy) {
                        showMessage(R.string.watch_faces_band_busy)
                        return@launch
                    }
                    GBApplication.deviceService(target).onInstallApp(uri, Bundle.EMPTY)
                    lastInstallTap = SystemClock.elapsedRealtime()
                    showMessage(R.string.watch_faces_transfer_started)
                } catch (e: IOException) {
                    LoggerFactory.getLogger(javaClass).warn("Cannot prepare Studio face {}", face.id, e)
                    showMessage(R.string.watch_faces_package_error)
                } finally {
                    openingInstaller = false
                }
            }
        }
        if (!opened) showMessage(R.string.watch_faces_need_connection)
    }

    private fun copyFacePackage(face: Face): File {
        val directory = File(cacheDir, "studio-faces")
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Could not create Studio cache")
        val file = File(directory, "${face.id}.face")
        val atomicFile = AtomicFile(file)
        val output = atomicFile.startWrite()
        try {
            assets.open("watchfaces/${face.packagePath}").use { it.copyTo(output) }
            atomicFile.finishWrite(output)
        } catch (e: IOException) {
            atomicFile.failWrite(output)
            throw e
        }
        return file
    }

    private fun selectFaceBand(@StringRes title: Int, action: (GBDevice) -> Unit): Boolean {
        val bands = pairedBands().filter {
            MiBand11CnWatchfaces.canManage(it) || MiBand11CnWatchfaces.requiresProductConfirmation(it)
        }
        fun select(band: GBDevice) {
            if (MiBand11CnWatchfaces.canManage(band)) action(band) else confirmProduct(band, action)
        }
        when (bands.size) {
            0 -> return false
            1 -> select(bands.first())
            else -> MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setItems(bands.map { it.aliasOrName }.toTypedArray()) { _, i -> select(bands[i]) }
                .show()
        }
        return true
    }

    private fun confirmProduct(band: GBDevice, action: (GBDevice) -> Unit) {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(24), dp(12), dp(24), 0)
        }
        val field = TextInputLayout(this).apply { hint = getString(R.string.watch_faces_cn_product_label) }
        val input = TextInputEditText(field.context).apply { setSingleLine() }
        field.addView(input, LinearLayout.LayoutParams(-1, -2))
        container.addView(field)
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.watch_faces_cn_product_title)
            .setMessage(R.string.watch_faces_cn_product_message)
            .setView(container)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok, null)
            .show()
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val current = pairedBands().firstOrNull { it.address == band.address }
            if (current == null || !current.isInitialized) {
                dialog.dismiss()
                showMessage(R.string.watch_faces_need_connection)
            } else if (MiBand11CnWatchfaces.confirmProduct(current, input.text.toString().trim())) {
                dialog.dismiss()
                requestFaceLists()
                action(current)
            } else {
                field.error = getString(R.string.watch_faces_cn_product_error)
            }
        }
    }

    private fun showMessage(@StringRes message: Int) {
        Snackbar.make(root, message, Snackbar.LENGTH_LONG).show()
    }

    private fun showDetails(face: Face) {
        selectedId = face.id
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
        val action = button(R.string.watch_faces_install_on_band) { useStudioFace(face) }
        detail.addView(action)
        if (!face.edited) detail.addView(button(R.string.studio_edit_face) { editFace(face) })
        detail.addView(button(R.string.zenpulse_expand_preview) { showFullscreenPreview(face) })
        val remove = button(R.string.watch_faces_remove_from_band) {
            val band = pairedBands().firstOrNull(MiBand11CnWatchfaces::canManage) ?: return@button
            MaterialAlertDialogBuilder(this)
                .setMessage(getString(R.string.watch_faces_confirm_remove, face.name, band.aliasOrName))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.watch_faces_remove_from_band) { _, _ ->
                    val target = pairedBands().firstOrNull { it.address == band.address }
                    if (target == null || !MiBand11CnWatchfaces.canManage(target)) {
                        showMessage(R.string.watch_faces_need_connection)
                    } else if (target.isBusy) {
                        showMessage(R.string.watch_faces_band_busy)
                    } else if (faceStatus(face, target) == FaceStatus.INSTALLED &&
                        installed[target.address]?.get(face.deviceId)?.canBeDeleted() == true) {
                        GBApplication.deviceService(target).onAppDelete(face.deviceId)
                    }
                }.show()
        }
        detail.addView(remove)
        refreshScreen = {
            val band = pairedBands().firstOrNull(MiBand11CnWatchfaces::canManage)
            val status = faceStatus(face, band)
            action.setText(status.label)
            action.isEnabled = status != FaceStatus.ACTIVE
            val canRemove = band?.let { installed[it.address]?.get(face.deviceId)?.canBeDeleted() } == true
            remove.visibility = if (status == FaceStatus.INSTALLED && canRemove) View.VISIBLE else View.GONE
        }
        refreshScreen()
        setContentView(root)
    }

    private fun editFace(face: Face) {
        lifecycleScope.launch {
            val editor = try {
                withContext(Dispatchers.IO) {
                    val bytes = assets.open("watchfaces/${face.packagePath}").use { it.readBytes() }
                    val blackArtwork = assets.open("watchfaces/amoled/${face.id}.png").use { it.readBytes() }
                    StudioFaceEditor(bytes, blackArtwork, faces.indexOf(face))
                }
            } catch (exception: Exception) {
                if (exception is kotlinx.coroutines.CancellationException) throw exception
                showMessage(R.string.watch_faces_package_error)
                return@launch
            }
            if (selectedId != face.id) return@launch
            val prefs = getSharedPreferences("studio_edits", MODE_PRIVATE)
            var options = StudioFaceEditor.Options(prefs.getInt("${face.id}.size", 1),
                prefs.getInt("${face.id}.hours", 0), prefs.getInt("${face.id}.background", 0))
            val content = LinearLayout(this@WatchFacesActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(8), dp(20), dp(8))
            }
            val artwork = ImageView(this@WatchFacesActivity).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = face.name
            }
            content.addView(artwork, LinearLayout.LayoutParams(-1, dp(200)))
            fun updatePreview() { artwork.setImageBitmap(editor.preview(options)) }
            fun choices(label: Int, values: List<Int>, selected: Int, change: (Int) -> Unit) {
                content.addView(text(getString(label)))
                val group = android.widget.RadioGroup(this@WatchFacesActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                }
                values.forEachIndexed { index, value ->
                    val choice = com.google.android.material.radiobutton.MaterialRadioButton(this@WatchFacesActivity).apply {
                        id = View.generateViewId()
                        setText(value)
                        minHeight = dp(48)
                    }
                    group.addView(choice, android.widget.RadioGroup.LayoutParams(0, -2, 1f))
                    if (index == selected) group.check(group.getChildAt(index).id)
                }
                group.setOnCheckedChangeListener { _, id ->
                    val index = group.indexOfChild(group.findViewById<View>(id))
                    if (index >= 0) {
                        change(index)
                        updatePreview()
                    }
                }
                content.addView(group)
            }
            choices(R.string.studio_text_size, listOf(R.string.studio_small, R.string.studio_standard, R.string.studio_large), options.size) {
                options = options.copy(size = it)
            }
            choices(R.string.studio_time_format, listOf(R.string.studio_original, R.string.studio_12h, R.string.studio_24h), options.hours) {
                options = options.copy(hours = it)
            }
            choices(R.string.studio_background, listOf(R.string.studio_original, R.string.studio_black, R.string.studio_white), options.background) {
                options = options.copy(background = it)
            }
            updatePreview()
            val scroll = ScrollView(this@WatchFacesActivity).apply { addView(content) }
            MaterialAlertDialogBuilder(this@WatchFacesActivity).setTitle(face.name)
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.studio_save_install) { _, _ ->
                    prefs.edit().putInt("${face.id}.size", options.size).putInt("${face.id}.hours", options.hours)
                        .putInt("${face.id}.background", options.background).apply()
                    installEditedFace(editor, options)
                }.show()
        }
    }

    private fun installEditedFace(editor: StudioFaceEditor, options: StudioFaceEditor.Options) {
        if (openingInstaller) return
        val opened = selectFaceBand(R.string.studio_save_install) { band ->
            if (band.isBusy) {
                showMessage(R.string.watch_faces_band_busy)
                return@selectFaceBand
            }
            val id = XiaomiWatchfaceService.toWatchfaceUUID(editor.id(options))
            val existing = installed[band.address]?.get(id)
            if (existing != null) {
                if (existing.isCanBeStarted()) GBApplication.deviceService(band).onAppStart(id, true)
                else showMessage(R.string.watch_faces_active)
                return@selectFaceBand
            }
            openingInstaller = true
            lifecycleScope.launch {
                try {
                    val file = withContext(Dispatchers.IO) {
                        val directory = File(cacheDir, "studio-faces")
                        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Studio cache")
                        val id = editor.id(options)
                        val bytes = editor.pack(options)
                        File(filesDir, "$id.png").outputStream().use {
                            editor.preview(options).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                        }
                        File(directory, "$id.face").apply { writeBytes(bytes) }
                    }
                    val target = pairedBands().firstOrNull { it.address == band.address && MiBand11CnWatchfaces.canManage(it) }
                    when {
                        target == null -> showMessage(R.string.watch_faces_need_connection)
                        target.isBusy -> showMessage(R.string.watch_faces_band_busy)
                        else -> {
                            val uri = FileProvider.getUriForFile(this@WatchFacesActivity, "$packageName.screenshot_provider", file)
                            GBApplication.deviceService(target).onInstallApp(uri, Bundle.EMPTY)
                            showMessage(R.string.watch_faces_transfer_started)
                        }
                    }
                } catch (exception: Exception) {
                    if (exception is kotlinx.coroutines.CancellationException) throw exception
                    showMessage(R.string.watch_faces_package_error)
                } finally {
                    openingInstaller = false
                }
            }
        }
        if (!opened) showMessage(R.string.watch_faces_need_connection)
    }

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
            val editedPreview = File(filesDir, "${face.id}.png")
            val image = if (face.edited && editedPreview.isFile) editedPreview.inputStream()
                else assets.open("watchfaces/${face.preview}")
            setImageBitmap(image.use { BitmapFactory.decodeStream(it, null, options) })
        } catch (e: IOException) {
            LoggerFactory.getLogger(javaClass).error("Cannot open watch face preview {}", face.id, e)
        }
    }

    private inner class FaceAdapter(private val select: (Face) -> Unit) :
        androidx.recyclerview.widget.ListAdapter<Entry, FaceAdapter.Holder>(object : androidx.recyclerview.widget.DiffUtil.ItemCallback<Entry>() {
            override fun areItemsTheSame(old: Entry, new: Entry): Boolean = old.face.id == new.face.id
            override fun areContentsTheSame(old: Entry, new: Entry): Boolean = old == new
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
            val entry = getItem(position)
            val face = entry.face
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
            column.addView(button(entry.status.label) { useStudioFace(face) }.apply {
                isEnabled = entry.status != FaceStatus.ACTIVE
            })
            holder.card.setOnClickListener { select(face) }
        }
    }
}
