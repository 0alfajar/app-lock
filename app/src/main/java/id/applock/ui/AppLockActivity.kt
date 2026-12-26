package id.applock.ui

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.graphics.drawable.ColorDrawable
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Switch
import android.widget.Toast
import id.applock.GateService
import id.applock.core.AppPreferences
import id.applock.core.DeviceBiometrics
import id.applock.core.InstalledApp
import id.applock.core.LockSession
import id.applock.core.Pin
import id.applock.core.launcherApps
import id.applock.gate.GateConnection

open class AppLockActivity : Activity() {
    private lateinit var preferences: AppPreferences
    private val biometrics by lazy { DeviceBiometrics(this) }
    private var authenticated = false
    private var generation = -1L
    private var backAction: (() -> Unit)? = null
    private var screenShown = false
    private var waitingForSettings = false
    private var permissionDeferred = false
    private var showingSettings = false
    private var searchQuery = ""
    private var lockedOnly = false
    private var biometricTest: CancellationSignal? = null
    private var refreshProtection: (() -> Unit)? = null
    private val onGateConnectionChanged: () -> Unit = { refreshProtection?.invoke() }

    private data class RetainedScreen(val authorizedGeneration: Long?, val settings: Boolean, val query: String, val selectedOnly: Boolean)

    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            lockSettings()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupWindow()
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        preferences = AppPreferences(this)
        @Suppress("DEPRECATION")
        (lastNonConfigurationInstance as? RetainedScreen)?.let {
            generation = it.authorizedGeneration ?: -1L
            authenticated = generation == LockSession.generation
            showingSettings = it.settings
            searchQuery = it.query
            lockedOnly = it.selectedOnly
        }
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenOff, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenOff, filter)
        }
    }

    override fun onResume() {
        super.onResume()
        LockSession.onForegroundChanged(packageName)
        if (waitingForSettings) {
            waitingForSettings = false
            if (authenticated && generation == LockSession.generation) {
                if (showingSettings) showUnlockMethods() else showNextStep()
                return
            }
        }
        if (authenticated && generation == LockSession.generation) {
            if (!screenShown) {
                if (showingSettings) showUnlockMethods() else showNextStep()
            }
            return
        }
        if (screenShown && !Pin.isSet(this)) return
        if (Pin.isSet(this)) showAccess() else showWelcome()
    }

    override fun onStart() {
        super.onStart()
        GateConnection.addListener(onGateConnectionChanged)
        onGateConnectionChanged()
    }

    override fun onStop() {
        GateConnection.removeListener(onGateConnectionChanged)
        biometricTest?.cancel()
        biometricTest = null
        if (!waitingForSettings && !isChangingConfigurations) lockSettings()
        super.onStop()
    }

    @Deprecated("Restores the in-memory screen when the window configuration changes.")
    override fun onRetainNonConfigurationInstance(): Any = RetainedScreen(
        generation.takeIf { authenticated },
        showingSettings,
        searchQuery,
        lockedOnly
    )

    override fun onDestroy() {
        unregisterReceiver(screenOff)
        super.onDestroy()
    }

    private fun lockSettings() {
        authenticated = false
        generation = -1
        waitingForSettings = false
        permissionDeferred = false
        screenShown = false
    }

    @Deprecated("Handled by the platform Back action.")
    override fun onBackPressed() {
        backAction?.invoke() ?: finish()
    }

    private fun display(screen: Screen, back: (() -> Unit)? = null) {
        screenShown = true
        backAction = back
        refreshProtection = null
        setContentView(screen)
    }

    private fun intro(title: String, body: String, button: String, next: () -> Unit): Screen =
        Screen(this, centerContent = true).apply {
            setHeader(toolbar("App Lock"))
            column.apply {
                addBlock(label(title, 34f, headline = true))
                addBlock(label(body, 16f, ui.muted), 12)
            }
            setFooter(action(button, primary = true, onClick = next))
        }

    private fun showWelcome() {
        display(intro(
            "Kunci aplikasi pilihan",
            "Buka aplikasi yang dikunci dengan PIN App Lock atau biometrik jika tersedia.",
            "Buat PIN App Lock"
        ) { showCreatePin() })
    }

    private fun authenticate() {
        authenticated = true
        generation = LockSession.generation
        showNextStep()
    }

    private fun showNextStep() {
        if (serviceEnabled() || permissionDeferred) showApps() else showPermission()
    }

    private fun showPermission() {
        showingSettings = false
        val screen = intro(
            "Aktifkan App Lock",
            "Di Aksesibilitas, pilih App Lock dan aktifkan layanannya. Setelah itu, kembali ke sini untuk memilih aplikasi.",
            "Buka Aksesibilitas",
            ::openAccessibility
        )
        screen.setFooter(action("Pilih aplikasi dulu") {
            permissionDeferred = true
            showApps()
        })
        display(screen)
    }

    private fun openAccessibility() = openSystemSettings(
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
        "Buka Aksesibilitas dari pengaturan HP."
    )

    private fun openSystemSettings(intent: Intent, fallback: String) {
        waitingForSettings = true
        try {
            startActivity(intent)
        } catch (error: android.content.ActivityNotFoundException) {
            waitingForSettings = false
            Toast.makeText(this, fallback, Toast.LENGTH_LONG).show()
        }
    }


    private fun showAccess() {
        lateinit var form: PinForm
        form = PinForm(this, "Buka App Lock", "Masukkan PIN App Lock.") { pin ->
            if (Pin.check(this, pin)) authenticate() else form.refreshCooldown(showWrong = true)
        }
        showPinForm(form, null)
        form.refreshCooldown()
    }

    private fun showCreatePin(first: String? = null, changing: Boolean = false) {
        lateinit var form: PinForm
        val title = when {
            first != null -> "Konfirmasi PIN"
            changing -> "Buat PIN baru"
            else -> "Buat PIN App Lock"
        }
        val hint = if (first != null) "Masukkan 4 angka yang sama." else "Pilih 4 angka untuk membuka aplikasi yang dikunci."
        form = PinForm(this, title, hint) { entered ->
            when {
                first == null -> showCreatePin(entered, changing)
                entered != first -> form.showError("PIN berbeda. Masukkan PIN yang sama.")
                else -> {
                    Pin.set(this, entered)
                    if (changing) {
                        Toast.makeText(this, "PIN diubah.", Toast.LENGTH_SHORT).show()
                        showUnlockMethods()
                    } else authenticate()
                }
            }
        }
        val back: () -> Unit = when {
            first != null -> ({ showCreatePin(changing = changing) })
            changing -> ::showUnlockMethods
            else -> ::showWelcome
        }
        showPinForm(form, back)
    }

    private fun showPinForm(form: PinForm, back: (() -> Unit)?) {
        display(pinScreen(form, back), back)
    }

    private fun showApps() {
        showingSettings = false
        val apps = launcherApps()
        val selected = preferences.selected.toMutableSet()
        val screen = Screen(this, scrollContent = false)
        val header = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val count = label("", 15f, ui.muted)
        count.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        val help = label("", 14f, ui.muted)
        val recover = action("Aktifkan App Lock") {
            if (serviceEnabled()) openAccessibility() else showPermission()
        }
        val search = EditText(this).apply {
            hint = "Cari aplikasi"
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_DONE
            setSingleLine()
            textSize = 16f
            setTextColor(ui.ink)
            setHintTextColor(ui.muted)
            background = surface(ui.input, 11)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            minHeight = dp(48)
            setText(searchQuery)
        }
        val empty = label("", 15f, ui.muted).apply {
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        lateinit var allFilter: android.widget.Button
        lateinit var lockedFilter: android.widget.Button
        lateinit var adapter: AppListAdapter

        fun updateProtection() {
            val connected = GateConnection.connected
            val enabled = serviceEnabled()
            val number = apps.count { it.packageName in selected }
            count.text = when {
                !connected && number > 0 -> "%d dipilih · Kunci tidak aktif".format(number)
                !connected -> "Kunci tidak aktif"
                number == 0 -> "Belum ada aplikasi yang dikunci"
                else -> "%d aplikasi dikunci".format(number)
            }
            recover.visibility = if (connected) View.GONE else View.VISIBLE
            recover.text = if (enabled) "Sambungkan ulang" else "Aktifkan App Lock"
            help.visibility = if (!connected && enabled) View.VISIBLE else View.GONE
            if (help.visibility == View.VISIBLE) {
                help.text = "Di Aksesibilitas, matikan lalu aktifkan kembali App Lock."
            }
        }

        fun filterApps() {
            updateProtection()
            allFilter.isSelected = !lockedOnly
            lockedFilter.isSelected = lockedOnly
            val query = search.text.toString().trim()
            val filtered = apps.filter { app ->
                (!lockedOnly || app.packageName in selected) &&
                    (app.label.contains(query, ignoreCase = true) || app.packageName.contains(query, ignoreCase = true))
            }
            empty.text = when {
                query.isNotEmpty() -> "Aplikasi tidak ditemukan."
                lockedOnly -> "Belum ada aplikasi yang dipilih."
                else -> "Belum ada aplikasi yang bisa dipilih."
            }
            adapter.submit(filtered)
        }

        adapter = AppListAdapter(selected) { app, checked ->
            preferences.setSelected(app.packageName, checked)
            if (checked) selected.add(app.packageName) else selected.remove(app.packageName)
            filterApps()
        }
        allFilter = filterButton("Semua") { lockedOnly = false; filterApps() }
        lockedFilter = filterButton("Dipilih") { lockedOnly = true; filterApps() }
        val tabs = LinearLayout(this).apply {
            addView(allFilter, LinearLayout.LayoutParams(0, -2, 1f))
            addView(lockedFilter, LinearLayout.LayoutParams(0, -2, 1f))
        }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(value: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(value: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = value?.toString().orEmpty()
                filterApps()
            }
            override fun afterTextChanged(value: Editable?) = Unit
        })
        val list = ListView(this).apply {
            divider = ColorDrawable(ui.line)
            dividerHeight = dp(1)
            itemsCanFocus = true
            this.adapter = adapter
        }
        val listArea = FrameLayout(this).apply {
            addView(list, FrameLayout.LayoutParams(-1, -1))
            addView(empty, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        }
        list.emptyView = empty
        val appBar = toolbar("App Lock", trailing = action("Pengaturan", onClick = ::showUnlockMethods))
        screen.setHeader(appBar)
        header.addBlock(count, 2)
        header.addBlock(help, 4)
        header.addBlock(recover, 4)
        screen.column.apply {
            isFocusableInTouchMode = true
            addBlock(header)
            addBlock(search, 12)
            addBlock(tabs, 4)
            addView(listArea, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        screen.onKeyboardVisibilityChanged = { shown ->
            val visibility = if (shown) View.GONE else View.VISIBLE
            appBar.visibility = visibility
            header.visibility = visibility
            tabs.visibility = visibility
        }
        filterApps()
        display(screen)
        refreshProtection = ::updateProtection
        screen.column.requestFocus()
    }

    private fun filterButton(title: String, onClick: () -> Unit) = action(title, onClick = onClick).apply {
        setTextColor(ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_selected), intArrayOf()),
            intArrayOf(ui.blue, ui.muted)
        ))
        background = android.graphics.drawable.StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_selected), surface(ui.input, 10))
            addState(intArrayOf(), surface(android.graphics.Color.TRANSPARENT, 10))
        }
    }

    private inner class AppListAdapter(
        private val selected: Set<String>,
        private val onChange: (InstalledApp, Boolean) -> Unit
    ) : BaseAdapter() {
        private var apps = emptyList<InstalledApp>()
        fun submit(items: List<InstalledApp>) {
            if (apps == items) return
            apps = items
            notifyDataSetChanged()
        }
        override fun getCount() = apps.size
        override fun getItem(position: Int) = apps[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val item = getItem(position)
            val row = convertView as? LinearLayout ?: LinearLayout(this@AppLockActivity).apply {
                gravity = Gravity.CENTER_VERTICAL
                val appIcon = ImageView(context).apply {
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }
                addView(appIcon, LinearLayout.LayoutParams(dp(32), dp(32)).apply { marginEnd = dp(12) })
                addView(switchControl("", false) {}, LinearLayout.LayoutParams(0, -2, 1f))
            }
            (row.getChildAt(0) as ImageView).setImageDrawable(item.info.loadIcon(packageManager))
            (row.getChildAt(1) as Switch).apply {
                setOnCheckedChangeListener(null)
                text = item.label
                isChecked = item.packageName in selected
                setOnCheckedChangeListener { _, checked -> onChange(item, checked) }
            }
            return row
        }
    }

    private fun showUnlockMethods() {
        showingSettings = true
        val allowFace = preferences.allowFaceUnlock
        val status = biometrics.status(allowFace)
        val method = biometrics.methodName
        val feedback = label("", 14f, ui.muted).apply {
            visibility = View.GONE
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        val biometricRows = mutableListOf<View>()
        when (status) {
            BiometricManager.BIOMETRIC_SUCCESS -> {
                biometricRows.add(switchControl(
                    "Minta $method otomatis", preferences.automaticBiometrics,
                    "Saat aplikasi yang dikunci dibuka."
                ) {
                    preferences.automaticBiometrics = it
                })
                biometricRows.add(settingAction("Coba $method") { testBiometrics(feedback) })
            }
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> biometricRows.add(settingAction("Daftarkan $method") {
                openSystemSettings(
                    Intent(Settings.ACTION_BIOMETRIC_ENROLL).putExtra(
                        Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED, biometrics.authenticators(allowFace)
                    ),
                    "Daftarkan biometrik dari pengaturan HP."
                )
            })
            else -> biometricRows.add(label("Biometrik belum tersedia. Gunakan PIN App Lock.", 15f, ui.muted).apply {
                setPadding(0, dp(14), 0, dp(14))
            })
        }
        if (biometrics.supportsFace) {
            biometricRows.add(switchControl(
                "Izinkan biometrik kelas 2",
                allowFace,
                "Di sebagian HP, pengenalan wajah memerlukan opsi ini."
            ) {
                preferences.allowFaceUnlock = it
                showUnlockMethods()
            })
        }
        val screen = Screen(this)
        screen.setHeader(toolbar("Pengaturan", ::showApps))
        screen.column.apply {
            addBlock(label("Biometrik", 15f, ui.muted, headline = true))
            addBlock(settingsGroup(*biometricRows.toTypedArray()), 8)
            addBlock(feedback, 6)
            if (!biometrics.supportsFace) {
                addBlock(label("Buka dengan wajah tidak tersedia untuk App Lock di HP ini.", 14f, ui.muted), 8)
            }
            addBlock(label("PIN App Lock", 15f, ui.muted, headline = true), 24)
            addBlock(settingsGroup(settingAction("Ubah PIN") { showCreatePin(changing = true) }), 8)
            addBlock(label("Aplikasi dikunci lagi saat ditinggalkan atau layar mati.", 14f, ui.muted), 8)
        }
        display(screen, ::showApps)
    }

    private fun testBiometrics(feedback: android.widget.TextView) {
        if (biometricTest != null) return
        feedback.visibility = View.GONE
        val signal = CancellationSignal()
        biometricTest = signal
        BiometricPrompt.Builder(this)
            .setTitle("Coba " + biometrics.methodName)
            .setAllowedAuthenticators(biometrics.authenticators(preferences.allowFaceUnlock))
            .setNegativeButton("Batal", mainExecutor) { _, _ ->
                if (biometricTest === signal) biometricTest = null
            }
            .build()
            .authenticate(signal, mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    showResult("Biometrik berhasil.")
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED ||
                        errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED
                    ) {
                        if (biometricTest === signal) biometricTest = null
                    } else showResult(errString)
                }
                private fun showResult(message: CharSequence) {
                    if (biometricTest !== signal) return
                    biometricTest = null
                    feedback.text = message
                    feedback.visibility = View.VISIBLE
                }
            })
    }

    private fun serviceEnabled(): Boolean {
        val name = ComponentName(this, GateService::class.java)
        val services = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        return services.orEmpty().split(':').any { ComponentName.unflattenFromString(it) == name }
    }

}
