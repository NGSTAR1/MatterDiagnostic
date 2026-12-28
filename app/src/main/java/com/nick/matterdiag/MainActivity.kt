package com.nick.matterdiag

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView

import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

import com.thingclips.smart.home.sdk.ThingHomeSdk
import com.thingclips.smart.home.sdk.bean.HomeBean
import com.thingclips.smart.home.sdk.callback.IThingGetHomeListCallback
import com.thingclips.smart.optimus.sdk.ThingOptimusSdk

import java.net.Inet4Address
import java.net.Inet6Address
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private val haLocalUrl =
        "http://192.168.0.225:8123"

    private val haRemoteUrl =
        "https://2oh3lkkpuoxoyoamsst87gbec93qeweb.ui.nabu.casa"

    private val matterServerUrl =
        "ws://192.168.0.225:5580/ws"

    private val googlePlayServicesPackage =
        "com.google.android.gms"

    private val googleMatterAction =
        "com.google.android.gms.home.matter.ACTION_START_COMMISSIONING"

    private val secureStore by lazy {
        SecureStore(applicationContext)
    }

    private val haClient by lazy {
        HomeAssistantClient(
            localUrl = haLocalUrl,
            remoteUrl = haRemoteUrl
        )
    }

    private val matterClient by lazy {
        HomeAssistantMatterClient(
            localUrl = haLocalUrl,
            remoteUrl = haRemoteUrl
        )
    }

    private val directMatterClient by lazy {
        MatterServerClient(
            websocketUrl = matterServerUrl
        )
    }

    private val watchStore by lazy {
        WatchStore(applicationContext)
    }

    private var matterDevices:
        List<HomeAssistantMatterClient.MatterDeviceInfo> =
        emptyList()

    private var selectedDevice:
        HomeAssistantMatterClient.MatterDeviceInfo? =
        null

    private lateinit var advancedDetails: TextView
    private lateinit var advancedButton: MaterialButton
    private lateinit var compareButton: MaterialButton

    private var tuyaSdkReady =
        false

    private lateinit var tuyaStatus:
        TextView

    private lateinit var tuyaDetails:
        TextView

    private lateinit var tuyaDiagnosticButton:
        MaterialButton

    private lateinit var googleStatus:
        TextView

    private lateinit var googleDetails:
        TextView

    private lateinit var qrPayloadInput:
        TextInputEditText

    private lateinit var haStatus:
        TextView

    private lateinit var haDetails:
        TextView

    private lateinit var haTokenWrapper:
        TextInputLayout

    private lateinit var haTokenInput:
        TextInputEditText

    private lateinit var haConnectButton:
        MaterialButton

    private lateinit var matterStatus:
        TextView

    private lateinit var matterDeviceSpinner:
        Spinner

    private lateinit var matterEntitySpinner:
        Spinner

    private lateinit var selectedDeviceDetails:
        TextView

    private lateinit var selectedEntityDetails:
        TextView

    private lateinit var entityLabel:
        TextView

    private lateinit var refreshMatterButton:
        MaterialButton

    private lateinit var matterServerSection:
        LinearLayout

    private lateinit var matterServerStatus:
        TextView

    private lateinit var matterServerDetails:
        TextView

    private lateinit var runMatterDiagnosticButton:
        MaterialButton

    private lateinit var watchSection:
        LinearLayout

    private lateinit var watchStatus:
        TextView

    private lateinit var watchDetails:
        TextView

    private lateinit var watchIntervalSpinner:
        Spinner

    private lateinit var startWatchButton:
        MaterialButton

    private lateinit var stopWatchButton:
        MaterialButton

    private val bg =
        Color.rgb(13, 18, 28)

    private val card =
        Color.rgb(24, 31, 44)

    private val card2 =
        Color.rgb(30, 40, 56)

    private val teal =
        Color.rgb(0, 200, 180)

    private val blue =
        Color.rgb(72, 145, 255)

    private val green =
        Color.rgb(74, 222, 128)

    private val orange =
        Color.rgb(251, 191, 36)

    private val red =
        Color.rgb(248, 113, 113)

    private val white =
        Color.rgb(242, 246, 252)

    private val muted =
        Color.rgb(160, 174, 192)

    private val uiHandler =
        Handler(Looper.getMainLooper())

    private val watchUiRunnable =
        object : Runnable {

            override fun run() {

                if (::watchStatus.isInitialized) {
                    refreshWatchUi()
                }

                uiHandler.postDelayed(
                    this,
                    5000L
                )
            }
        }

    private val googleTraceHandler =
        Handler(Looper.getMainLooper())

    private var googleCommissioningStartedAt =
        0L

    private val googleTrace30 =
        Runnable {

            if (googleCommissioningStartedAt > 0L) {
                log(
                    "GOOGLE MATTER: commissioning UI still open after 30 seconds."
                )
            }
        }

    private val googleTrace60 =
        Runnable {

            if (googleCommissioningStartedAt > 0L) {
                log(
                    "GOOGLE MATTER: commissioning UI still open after 60 seconds."
                )
            }
        }

    private val googleTrace120 =
        Runnable {

            if (googleCommissioningStartedAt > 0L) {
                log(
                    "GOOGLE MATTER: commissioning UI still open after 120 seconds."
                )
            }
        }

    private val watchIntervalLabels =
        listOf(
            "1 minute",
            "5 minutes",
            "15 minutes",
            "30 minutes"
        )

    private val watchIntervalValues =
        listOf(
            60000L,
            300000L,
            900000L,
            1800000L
        )

    private val notificationPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) {
            startSelectedWatchNow()
        }

    private val googleMatterLauncher =
        registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->

            val duration =
                if (googleCommissioningStartedAt > 0L) {
                    System.currentTimeMillis() -
                        googleCommissioningStartedAt
                } else {
                    0L
                }

            stopGoogleCommissioningTrace()

            log(
                "--- GOOGLE MATTER RESULT ---"
            )

            log(
                "Result code: ${result.resultCode}"
            )

            if (duration > 0L) {
                log(
                    "Google Matter UI duration: " +
                        formatDurationPrecise(duration)
                )
            }

            when (result.resultCode) {

                Activity.RESULT_OK -> {

                    googleStatus.text =
                        "● MATTER FLOW COMPLETED"

                    googleStatus.setTextColor(
                        green
                    )
                }

                Activity.RESULT_CANCELED -> {

                    googleStatus.text =
                        "● MATTER FLOW CLOSED"

                    googleStatus.setTextColor(
                        orange
                    )
                }

                else -> {

                    googleStatus.text =
                        "● MATTER RESULT RECEIVED"

                    googleStatus.setTextColor(
                        orange
                    )
                }
            }
        }

    override fun onCreate(
        savedInstanceState: Bundle?
    ) {

        super.onCreate(savedInstanceState)

        window.statusBarColor =
            bg

        window.navigationBarColor =
            bg

        val root =
            LinearLayout(this).apply {

                orientation =
                    LinearLayout.VERTICAL

                setPadding(
                    dp(18),
                    dp(20),
                    dp(18),
                    dp(40)
                )

                setBackgroundColor(
                    bg
                )
            }

        val scroll =
            ScrollView(this).apply {

                setBackgroundColor(
                    bg
                )

                isFillViewport =
                    true

                addView(
                    root
                )
            }

        setContentView(
            scroll
        )

        root.addView(
            TextView(this).apply {

                text =
                    "◈"

                textSize =
                    34f

                setTextColor(
                    teal
                )
            }
        )

        root.addView(
            TextView(this).apply {

                text =
                    "Matter Diagnostic"

                textSize =
                    28f

                setTextColor(
                    white
                )

                setTypeface(
                    null,
                    Typeface.BOLD
                )
            }
        )

        root.addView(
            TextView(this).apply {

                text =
                    "Tuya • Google Matter • Home Assistant"

                textSize =
                    14f

                setTextColor(
                    muted
                )
            }
        )

        spacer(
            root,
            14
        )

        val logsButton =
            secondaryButton(
                "VIEW DIAGNOSTIC LOGS"
            )

        root.addView(
            logsButton
        )

        logsButton.setOnClickListener {

            startActivity(
                Intent(
                    this,
                    LogsActivity::class.java
                )
            )
        }

        spacer(
            root,
            16
        )

        // =================================================
        // TUYA
        // =================================================

        val tuyaCard =
            cardView()

        val tuyaLayout =
            verticalContainer()

        tuyaLayout.addView(
            sectionTitle(
                "TUYA SDK • CLOUD DIAGNOSTICS"
            )
        )

        tuyaStatus =
            statusText(
                "● Initialising...",
                orange
            )

        tuyaDetails =
            normalText(
                "Starting ThingHomeSdk and ThingOptimusSdk..."
            )

        tuyaDiagnosticButton =
            primaryButton(
                "OPEN TUYA MATTER DIAGNOSTICS"
            ).apply {

                isEnabled =
                    false

                alpha =
                    0.45f
            }

        tuyaLayout.addView(
            tuyaStatus
        )

        tuyaLayout.addView(
            tuyaDetails
        )

        tuyaLayout.addView(
            tuyaDiagnosticButton
        )

        tuyaCard.addView(
            tuyaLayout
        )

        root.addView(
            tuyaCard
        )

        spacer(
            root,
            14
        )

        // =================================================
        // GOOGLE
        // =================================================

        val googleCard =
            cardView()

        val googleLayout =
            verticalContainer()

        googleLayout.addView(
            sectionTitle(
                "GOOGLE PLAY SERVICES • MATTER"
            )
        )

        googleStatus =
            statusText(
                "● Running preflight...",
                orange
            )

        googleDetails =
            normalText(
                "Inspecting Android network and Google Play services..."
            )

        val googlePreflightButton =
            primaryButton(
                "RUN GOOGLE NETWORK PREFLIGHT"
            )

        val qrWrapper =
            inputWrapper(
                "Optional Matter payload — MT:..."
            )

        qrPayloadInput =
            TextInputEditText(this).apply {

                setTextColor(
                    white
                )

                inputType =
                    InputType.TYPE_CLASS_TEXT or
                        InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            }

        qrWrapper.addView(
            qrPayloadInput
        )

        val googleLaunchButton =
            secondaryButton(
                "LAUNCH GOOGLE MATTER TEST"
            )

        googleLayout.addView(
            googleStatus
        )

        googleLayout.addView(
            googleDetails
        )

        googleLayout.addView(
            googlePreflightButton
        )

        spacer(
            googleLayout,
            12
        )

        googleLayout.addView(
            qrWrapper
        )

        spacer(
            googleLayout,
            10
        )

        googleLayout.addView(
            googleLaunchButton
        )

        googleCard.addView(
            googleLayout
        )

        root.addView(
            googleCard
        )

        spacer(
            root,
            14
        )

        // =================================================
        // HOME ASSISTANT
        // =================================================

        val haCard =
            cardView()

        val haLayout =
            verticalContainer()

        haLayout.addView(
            sectionTitle(
                "HOME ASSISTANT"
            )
        )

        haStatus =
            statusText(
                "● Checking...",
                orange
            )

        haDetails =
            normalText(
                "Local: $haLocalUrl\n" +
                    "Remote: Nabu Casa"
            )

        haTokenWrapper =
            inputWrapper(
                "Long-lived access token"
            )

        haTokenInput =
            TextInputEditText(this).apply {

                setTextColor(
                    white
                )

                inputType =
                    InputType.TYPE_CLASS_TEXT or
                        InputType.TYPE_TEXT_VARIATION_PASSWORD
            }

        haTokenWrapper.addView(
            haTokenInput
        )

        haConnectButton =
            primaryButton(
                "SAVE TOKEN & CONNECT"
            )

        haLayout.addView(
            haStatus
        )

        haLayout.addView(
            haDetails
        )

        haLayout.addView(
            haTokenWrapper
        )

        spacer(
            haLayout,
            10
        )

        haLayout.addView(
            haConnectButton
        )

        haCard.addView(
            haLayout
        )

        root.addView(
            haCard
        )

        spacer(
            root,
            14
        )

        // =================================================
        // MATTER DEVICES
        // =================================================

        val matterCard =
            cardView()

        val matterLayout =
            verticalContainer()

        matterLayout.addView(
            sectionTitle(
                "HOME ASSISTANT MATTER DEVICES"
            )
        )

        matterStatus =
            statusText(
                "● Waiting for Home Assistant",
                muted
            )

        matterLayout.addView(
            matterStatus
        )

        refreshMatterButton =
            primaryButton(
                "REFRESH MATTER DEVICES"
            ).apply {

                isEnabled =
                    false

                alpha =
                    0.45f
            }

        matterLayout.addView(
            refreshMatterButton
        )

        spacer(
            matterLayout,
            14
        )

        matterLayout.addView(
            littleLabel(
                "MATTER DEVICE"
            )
        )

        matterDeviceSpinner =
            Spinner(this).apply {

                background =
                    roundedBackground(
                        card2,
                        12
                    )

                visibility =
                    View.GONE
            }

        matterLayout.addView(
            matterDeviceSpinner
        )

        spacer(
            matterLayout,
            12
        )

        selectedDeviceDetails =
            normalText(
                "Select a Matter device."
            ).apply {

                visibility =
                    View.GONE
            }

        matterLayout.addView(
            selectedDeviceDetails
        )

        entityLabel =
            littleLabel(
                "ENTITY"
            ).apply {

                visibility =
                    View.GONE
            }

        matterLayout.addView(
            entityLabel
        )

        matterEntitySpinner =
            Spinner(this).apply {

                background =
                    roundedBackground(
                        card2,
                        12
                    )

                visibility =
                    View.GONE
            }

        matterLayout.addView(
            matterEntitySpinner
        )

        spacer(
            matterLayout,
            10
        )

        selectedEntityDetails =
            normalText(
                ""
            ).apply {

                visibility =
                    View.GONE
            }

        matterLayout.addView(
            selectedEntityDetails
        )

        matterServerSection =
            LinearLayout(this).apply {

                orientation =
                    LinearLayout.VERTICAL

                visibility =
                    View.GONE
            }

        spacer(
            matterServerSection,
            12
        )

        matterServerSection.addView(
            littleLabel(
                "DIRECT MATTER SERVER DIAGNOSTIC"
            )
        )

        matterServerStatus =
            statusText(
                "● READY",
                muted
            )

        matterServerDetails =
            normalText(
                "Select a Matter node."
            )

        runMatterDiagnosticButton =
            secondaryButton(
                "RUN NODE DIAGNOSTIC"
            )

        matterServerSection.addView(
            matterServerStatus
        )

        matterServerSection.addView(
            matterServerDetails
        )

        matterServerSection.addView(
            runMatterDiagnosticButton
        )

        advancedButton = secondaryButton("DEEP SESSION & DISCOVERY TEST")
        compareButton = secondaryButton("COMPARE WITH ANOTHER NODE")
        advancedDetails = normalText("Read-only live attribute and discovery probes.")
        matterServerSection.addView(advancedButton)
        matterServerSection.addView(compareButton)
        matterServerSection.addView(advancedDetails)

        matterLayout.addView(
            matterServerSection
        )

        watchSection =
            LinearLayout(this).apply {

                orientation =
                    LinearLayout.VERTICAL

                visibility =
                    View.GONE
            }

        spacer(
            watchSection,
            18
        )

        watchSection.addView(
            littleLabel(
                "BACKGROUND NODE WATCH"
            )
        )

        watchStatus =
            statusText(
                "● READY",
                muted
            )

        watchDetails =
            normalText(
                "Monitor this Matter node while the phone is locked."
            )

        watchSection.addView(
            watchStatus
        )

        watchSection.addView(
            watchDetails
        )

        watchSection.addView(
            littleLabel(
                "CHECK INTERVAL"
            )
        )

        watchIntervalSpinner =
            Spinner(this).apply {

                background =
                    roundedBackground(
                        card2,
                        12
                    )

                adapter =
                    darkSpinnerAdapter(
                        watchIntervalLabels
                    )

                setSelection(
                    1
                )
            }

        watchSection.addView(
            watchIntervalSpinner
        )

        spacer(
            watchSection,
            10
        )

        startWatchButton =
            primaryButton(
                "START WATCH"
            )

        stopWatchButton =
            MaterialButton(this).apply {

                text =
                    "STOP WATCH"

                setTextColor(
                    red
                )

                setBackgroundColor(
                    card2
                )

                cornerRadius =
                    dp(14)

                isAllCaps =
                    false

                visibility =
                    View.GONE
            }

        watchSection.addView(
            startWatchButton
        )

        spacer(
            watchSection,
            8
        )

        watchSection.addView(
            stopWatchButton
        )

        matterLayout.addView(
            watchSection
        )

        matterCard.addView(
            matterLayout
        )

        root.addView(
            matterCard
        )

        // =================================================
        // INIT TUYA
        // =================================================

        try {

            ThingHomeSdk.setDebugMode(
                true
            )

            ThingHomeSdk.init(
                application
            )

            ThingOptimusSdk.init(
                application
            )

            tuyaSdkReady =
                true

            tuyaStatus.text =
                "● SDK ONLINE"

            tuyaStatus.setTextColor(
                green
            )

            tuyaDiagnosticButton.isEnabled =
                true

            tuyaDiagnosticButton.alpha =
                1f

            log(
                "ThingHomeSdk: SUCCESS"
            )

            log(
                "ThingOptimusSdk: SUCCESS"
            )

            runTuyaDiagnostics()

        } catch (
            t: Throwable
        ) {

            tuyaSdkReady =
                false

            tuyaStatus.text =
                "● SDK ERROR"

            tuyaStatus.setTextColor(
                red
            )

            tuyaDetails.text =
                "${t.javaClass.simpleName}\n" +
                    "${t.message ?: "No message"}"

            log(
                "Tuya SDK ERROR: ${t.message}"
            )
        }

        runGoogleNetworkPreflight()

        googlePreflightButton.setOnClickListener {

            runGoogleNetworkPreflight()
        }

        googleLaunchButton.setOnClickListener {

            runGoogleNetworkPreflight()

            launchGoogleMatterTest()
        }

        // =================================================
        // TUYA BUTTON
        // =================================================

        tuyaDiagnosticButton.setOnClickListener {

            runTuyaDiagnostics()

            TuyaMatterDiagnosticsDialog(
                this
            ).show()
        }

        // =================================================
        // HA
        // =================================================

        if (
            secureStore.contains(
                "ha_token"
            )
        ) {

            haTokenWrapper.visibility =
                View.GONE

            haConnectButton.text =
                "TEST HOME ASSISTANT"

            testHomeAssistant()

        } else {

            haStatus.text =
                "● TOKEN REQUIRED"

            haStatus.setTextColor(
                orange
            )
        }

        haConnectButton.setOnClickListener {

            val entered =
                haTokenInput.text
                    ?.toString()
                    ?.trim()
                    .orEmpty()

            if (
                !secureStore.contains(
                    "ha_token"
                ) &&
                entered.isNotBlank()
            ) {

                secureStore.putString(
                    "ha_token",
                    entered
                )

                haTokenInput.setText(
                    ""
                )

                haTokenWrapper.visibility =
                    View.GONE

                haConnectButton.text =
                    "TEST HOME ASSISTANT"
            }

            testHomeAssistant()
        }

        refreshMatterButton.setOnClickListener {

            discoverMatterDevices()
        }

        matterDeviceSpinner.onItemSelectedListener =
            object :
                AdapterView.OnItemSelectedListener {

                override fun onItemSelected(
                    parent: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {

                    if (
                        position !in
                        matterDevices.indices
                    ) {
                        return
                    }

                    showSelectedDevice(
                        matterDevices[position]
                    )
                }

                override fun onNothingSelected(
                    parent: AdapterView<*>?
                ) {
                }
            }

        matterEntitySpinner.onItemSelectedListener =
            object :
                AdapterView.OnItemSelectedListener {

                override fun onItemSelected(
                    parent: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {

                    val device =
                        selectedDevice
                            ?: return

                    if (
                        position !in
                        device.entities.indices
                    ) {
                        return
                    }

                    showSelectedEntity(
                        device.entities[position]
                    )
                }

                override fun onNothingSelected(
                    parent: AdapterView<*>?
                ) {
                }
            }

        runMatterDiagnosticButton.setOnClickListener {

            runSelectedMatterServerDiagnostic()
        }

        advancedButton.setOnClickListener {
            selectedDevice?.let { runAdvancedComparison(it, null) }
        }
        compareButton.setOnClickListener {
            val selected = selectedDevice ?: return@setOnClickListener
            val choices = matterDevices.filter { it.nodeId?.toLongOrNull() != null && it.nodeId != selected.nodeId }
                .sortedWith(compareBy<HomeAssistantMatterClient.MatterDeviceInfo> {
                    !it.name.startsWith("MOES", ignoreCase = true)
                }.thenBy { it.name })
            if (choices.isEmpty()) return@setOnClickListener
            androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Choose comparison node")
                .setItems(choices.map { "${it.name} • Node ${it.nodeId}" }.toTypedArray()) { _, which ->
                    runAdvancedComparison(selected, choices[which])
                }.show()
        }

        startWatchButton.setOnClickListener {

            startSelectedWatch()
        }

        stopWatchButton.setOnClickListener {

            stopCurrentWatch()
        }

        refreshWatchUi()
    }

    override fun onResume() {

        super.onResume()

        uiHandler.removeCallbacks(
            watchUiRunnable
        )

        uiHandler.post(
            watchUiRunnable
        )
    }

    override fun onPause() {

        uiHandler.removeCallbacks(
            watchUiRunnable
        )

        super.onPause()
    }

    private fun runTuyaDiagnostics() {

        if (!tuyaSdkReady) {

            tuyaStatus.text =
                "● SDK NOT READY"

            tuyaStatus.setTextColor(
                red
            )

            return
        }

        val loggedIn =
            try {

                ThingHomeSdk
                    .getUserInstance()
                    .isLogin

            } catch (
                t: Throwable
            ) {

                false
            }

        if (!loggedIn) {

            tuyaStatus.text =
                "● LOGIN REQUIRED"

            tuyaStatus.setTextColor(
                orange
            )

            tuyaDetails.text =
                "ThingHomeSdk: ✓\n" +
                    "ThingOptimusSdk: ✓\n" +
                    "Account session: NOT LOGGED IN"

            return
        }

        tuyaStatus.text =
            "● CHECKING CLOUD..."

        tuyaStatus.setTextColor(
            orange
        )

        val started =
            System.currentTimeMillis()

        ThingHomeSdk
            .getHomeManagerInstance()
            .queryHomeList(
                object :
                    IThingGetHomeListCallback {

                    override fun onSuccess(
                        homeBeans:
                            MutableList<HomeBean>?
                    ) {

                        runOnUiThread {

                            val elapsed =
                                System.currentTimeMillis() -
                                    started

                            val homes =
                                homeBeans.orEmpty()

                            val diagHomes =
                                homes.filter {

                                    it.name.equals(
                                        "Matter Diagnostic",
                                        ignoreCase = true
                                    )
                                }

                            val cachedHomeId =
                                getSharedPreferences(
                                    "matter_diag",
                                    MODE_PRIVATE
                                ).getLong(
                                    "home_id",
                                    0L
                                )

                            val report =
                                StringBuilder()

                            report.append(
                                "ThingHomeSdk: ✓\n"
                            )

                            report.append(
                                "ThingOptimusSdk: ✓\n"
                            )

                            report.append(
                                "Account session: LOGGED IN ✓\n"
                            )

                            report.append(
                                "Tuya Cloud: REACHABLE ✓\n"
                            )

                            report.append(
                                "Cloud response: ${elapsed} ms\n\n"
                            )

                            report.append(
                                "Homes: ${homes.size}\n"
                            )

                            report.append(
                                "Matter Diagnostic Homes: ${diagHomes.size}\n"
                            )

                            if (cachedHomeId != 0L) {

                                report.append(
                                    "Cached diagnostic Home ID: $cachedHomeId\n"
                                )
                            }

                            if (diagHomes.isNotEmpty()) {

                                report.append(
                                    "\nDiagnostic Home IDs:\n"
                                )

                                for (home in diagHomes) {

                                    report.append(
                                        "• ${home.homeId}"
                                    )

                                    if (
                                        home.homeId ==
                                        cachedHomeId
                                    ) {

                                        report.append(
                                            " ← cached"
                                        )
                                    }

                                    report.append(
                                        "\n"
                                    )
                                }
                            }

                            if (diagHomes.size > 1) {

                                report.append(
                                    "\n⚠ Duplicate Matter Diagnostic Homes detected."
                                )
                            }

                            tuyaStatus.text =
                                "● TUYA HEALTHY"

                            tuyaStatus.setTextColor(
                                green
                            )

                            tuyaDetails.text =
                                report.toString()

                            log(
                                "--- TUYA DIAGNOSTIC ---\n$report"
                            )
                        }
                    }

                    override fun onError(
                        errorCode: String?,
                        error: String?
                    ) {

                        runOnUiThread {

                            tuyaStatus.text =
                                "● TUYA CLOUD ERROR"

                            tuyaStatus.setTextColor(
                                red
                            )

                            tuyaDetails.text =
                                "Code: ${errorCode ?: "(none)"}\n" +
                                    "Message: ${error ?: "(none)"}"

                            log(
                                "TUYA CLOUD ERROR: " +
                                    "${errorCode ?: "(none)"} " +
                                    "${error ?: "(none)"}"
                            )
                        }
                    }
                }
            )
    }

    private fun runGoogleNetworkPreflight() {

        val report =
            StringBuilder()

        var wifiDefault =
            false

        var validated =
            false

        var captivePortal =
            false

        var internetCapability =
            false

        var vpnDefault =
            false

        try {

            report.append(
                "Phone: ${Build.MANUFACTURER} ${Build.MODEL}\n"
            )

            report.append(
                "Android: ${Build.VERSION.RELEASE} " +
                    "(API ${Build.VERSION.SDK_INT})\n\n"
            )

            val playInfo =
                try {

                    packageManager.getPackageInfo(
                        googlePlayServicesPackage,
                        0
                    )

                } catch (
                    e: PackageManager.NameNotFoundException
                ) {

                    null
                }

            if (playInfo != null) {

                val version =
                    playInfo.versionName
                        ?: "(unknown)"

                val versionCode =
                    if (
                        Build.VERSION.SDK_INT >=
                        Build.VERSION_CODES.P
                    ) {

                        playInfo.longVersionCode

                    } else {

                        @Suppress("DEPRECATION")
                        playInfo.versionCode.toLong()
                    }

                report.append(
                    "Google Play services\n"
                )

                report.append(
                    "Version: $version\n"
                )

                report.append(
                    "Version code: $versionCode\n"
                )

                report.append(
                    "Home APIs 1.10.1 baseline 26.34.30: " +
                        if (
                            versionAtLeast(
                                version,
                                26,
                                34,
                                30
                            ) == true
                        ) {
                            "✓\n"
                        } else {
                            "BELOW / UNKNOWN\n"
                        }
                )

                report.append(
                    "Home APIs 1.11 baseline 26.36.25: " +
                        if (
                            versionAtLeast(
                                version,
                                26,
                                36,
                                25
                            ) == true
                        ) {
                            "✓\n"
                        } else {
                            "not met\n"
                        }
                )

                report.append(
                    "Note: our commissioning test does not depend on Home APIs 1.11.\n"
                )
            }

            val matterIntent =
                Intent(
                    googleMatterAction
                ).apply {

                    setPackage(
                        googlePlayServicesPackage
                    )
                }

            val resolved =
                packageManager.resolveActivity(
                    matterIntent,
                    PackageManager.MATCH_DEFAULT_ONLY
                )

            report.append(
                "\nMatter commissioning entry point: " +
                    if (resolved != null) {
                        "✓ AVAILABLE\n"
                    } else {
                        "NOT RESOLVED\n"
                    }
            )

            val cm =
                getSystemService(
                    CONNECTIVITY_SERVICE
                ) as ConnectivityManager

            val activeNetwork =
                cm.activeNetwork

            val caps =
                if (activeNetwork != null) {

                    cm.getNetworkCapabilities(
                        activeNetwork
                    )

                } else {
                    null
                }

            val link =
                if (activeNetwork != null) {

                    cm.getLinkProperties(
                        activeNetwork
                    )

                } else {
                    null
                }

            wifiDefault =
                caps?.hasTransport(
                    NetworkCapabilities.TRANSPORT_WIFI
                ) == true

            val cellularDefault =
                caps?.hasTransport(
                    NetworkCapabilities.TRANSPORT_CELLULAR
                ) == true

            vpnDefault =
                caps?.hasTransport(
                    NetworkCapabilities.TRANSPORT_VPN
                ) == true

            internetCapability =
                caps?.hasCapability(
                    NetworkCapabilities.NET_CAPABILITY_INTERNET
                ) == true

            validated =
                caps?.hasCapability(
                    NetworkCapabilities.NET_CAPABILITY_VALIDATED
                ) == true

            captivePortal =
                caps?.hasCapability(
                    NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL
                ) == true

            val metered =
                caps?.hasCapability(
                    NetworkCapabilities.NET_CAPABILITY_NOT_METERED
                ) != true

            val allNetworks =
                cm.allNetworks

            val cellularAvailable =
                allNetworks.any {

                    cm.getNetworkCapabilities(
                        it
                    )?.hasTransport(
                        NetworkCapabilities.TRANSPORT_CELLULAR
                    ) == true
                }

            val vpnAvailable =
                allNetworks.any {

                    cm.getNetworkCapabilities(
                        it
                    )?.hasTransport(
                        NetworkCapabilities.TRANSPORT_VPN
                    ) == true
                }

            report.append(
                "\nACTIVE NETWORK\n"
            )

            report.append(
                "Wi-Fi is default: $wifiDefault\n"
            )

            report.append(
                "Cellular is default: $cellularDefault\n"
            )

            report.append(
                "VPN is default: $vpnDefault\n"
            )

            report.append(
                "Cellular network present: $cellularAvailable\n"
            )

            report.append(
                "VPN network present: $vpnAvailable\n"
            )

            report.append(
                "INTERNET capability: $internetCapability\n"
            )

            report.append(
                "VALIDATED: $validated\n"
            )

            report.append(
                "Captive portal: $captivePortal\n"
            )

            report.append(
                "Metered: $metered\n"
            )

            if (wifiDefault) {

                val wifiInfo =
                    caps?.transportInfo
                        as? WifiInfo

                if (wifiInfo != null) {

                    val rawSsid =
                        try {
                            wifiInfo.ssid
                        } catch (
                            t: Throwable
                        ) {
                            null
                        }

                    if (
                        !rawSsid.isNullOrBlank() &&
                        rawSsid !=
                        WifiManager.UNKNOWN_SSID
                    ) {

                        report.append(
                            "SSID: ${rawSsid.trim('"')}\n"
                        )
                    }
                }
            }

            if (link != null) {

                report.append(
                    "\nINTERFACE\n"
                )

                report.append(
                    "Name: ${link.interfaceName ?: "(unknown)"}\n"
                )

                report.append(
                    "\nIP ADDRESSES\n"
                )

                for (item in link.linkAddresses) {

                    val address =
                        item.address

                    val type =
                        when (address) {

                            is Inet4Address ->
                                "IPv4"

                            is Inet6Address ->
                                if (
                                    address.isLinkLocalAddress
                                ) {
                                    "IPv6 link-local"
                                } else {
                                    "IPv6"
                                }

                            else ->
                                "IP"
                        }

                    report.append(
                        "$type: " +
                            "${address.hostAddress}" +
                            "/${item.prefixLength}\n"
                    )
                }

                report.append(
                    "\nDNS SERVERS\n"
                )

                for (dns in link.dnsServers) {

                    report.append(
                        "• ${dns.hostAddress}\n"
                    )
                }

                report.append(
                    "\nDEFAULT ROUTES\n"
                )

                val defaultRoutes =
                    link.routes.filter {

                        try {
                            it.isDefaultRoute
                        } catch (
                            t: Throwable
                        ) {
                            false
                        }
                    }

                if (defaultRoutes.isEmpty()) {

                    report.append(
                        "No default route reported\n"
                    )

                } else {

                    for (route in defaultRoutes) {

                        report.append(
                            "• ${route.destination}"
                        )

                        val gateway =
                            route.gateway

                        if (gateway != null) {

                            report.append(
                                " via ${gateway.hostAddress}"
                            )
                        }

                        report.append(
                            "\n"
                        )
                    }
                }

                if (
                    Build.VERSION.SDK_INT >=
                    Build.VERSION_CODES.P
                ) {

                    report.append(
                        "\nPrivate DNS active: ${link.isPrivateDnsActive}\n"
                    )

                    if (
                        !link.privateDnsServerName.isNullOrBlank()
                    ) {

                        report.append(
                            "Private DNS server: ${link.privateDnsServerName}\n"
                        )
                    }
                }
            }

            val bluetoothManager =
                getSystemService(
                    BluetoothManager::class.java
                )

            val adapter =
                bluetoothManager.adapter

            report.append(
                "\nBLUETOOTH / LOCATION\n"
            )

            report.append(
                "BLE hardware: " +
                    if (
                        packageManager.hasSystemFeature(
                            PackageManager.FEATURE_BLUETOOTH_LE
                        )
                    ) {
                        "✓\n"
                    } else {
                        "NO\n"
                    }
            )

            if (adapter != null) {

                try {

                    report.append(
                        "Bluetooth enabled: ${adapter.isEnabled}\n"
                    )

                } catch (
                    e: SecurityException
                ) {

                    report.append(
                        "Bluetooth enabled: permission protected\n"
                    )
                }
            }

            val locationManager =
                getSystemService(
                    LOCATION_SERVICE
                ) as LocationManager

            val locationEnabled =
                if (
                    Build.VERSION.SDK_INT >=
                    Build.VERSION_CODES.P
                ) {

                    locationManager.isLocationEnabled

                } else {

                    locationManager.isProviderEnabled(
                        LocationManager.GPS_PROVIDER
                    ) ||
                        locationManager.isProviderEnabled(
                            LocationManager.NETWORK_PROVIDER
                        )
                }

            report.append(
                "Location services enabled: $locationEnabled\n"
            )

            report.append(
                "\nPREFLIGHT RESULT\n"
            )

            when {

                !wifiDefault -> {

                    report.append(
                        "⚠ Wi-Fi is NOT the current default network."
                    )

                    googleStatus.text =
                        "● WIFI NOT DEFAULT"

                    googleStatus.setTextColor(
                        orange
                    )
                }

                !internetCapability -> {

                    report.append(
                        "✗ Android does not report INTERNET capability."
                    )

                    googleStatus.text =
                        "● NETWORK PROBLEM"

                    googleStatus.setTextColor(
                        red
                    )
                }

                captivePortal -> {

                    report.append(
                        "✗ Android reports a captive portal."
                    )

                    googleStatus.text =
                        "● CAPTIVE PORTAL"

                    googleStatus.setTextColor(
                        red
                    )
                }

                !validated -> {

                    report.append(
                        "⚠ Wi-Fi connected but Android has not validated Internet."
                    )

                    googleStatus.text =
                        "● WIFI NOT VALIDATED"

                    googleStatus.setTextColor(
                        orange
                    )
                }

                vpnDefault -> {

                    report.append(
                        "⚠ Network validated, but VPN is default."
                    )

                    googleStatus.text =
                        "● VALIDATED • VPN ACTIVE"

                    googleStatus.setTextColor(
                        orange
                    )
                }

                else -> {

                    report.append(
                        "✓ Wi-Fi is default and Android reports it as VALIDATED."
                    )

                    googleStatus.text =
                        "● NETWORK PREFLIGHT PASS"

                    googleStatus.setTextColor(
                        green
                    )
                }
            }

        } catch (
            t: Throwable
        ) {

            googleStatus.text =
                "● PREFLIGHT ERROR"

            googleStatus.setTextColor(
                red
            )

            report.append(
                "\nERROR\n" +
                    "${t.javaClass.simpleName}: " +
                    "${t.message ?: "No message"}"
            )
        }

        googleDetails.text =
            report.toString()

        log(
            "--- GOOGLE NETWORK PREFLIGHT ---\n$report"
        )
    }

    private fun launchGoogleMatterTest() {

        val payload =
            qrPayloadInput.text
                ?.toString()
                ?.trim()
                .orEmpty()

        val intent =
            if (
                payload.startsWith(
                    "MT:",
                    ignoreCase = true
                )
            ) {

                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse(payload)
                ).apply {

                    setPackage(
                        googlePlayServicesPackage
                    )
                }

            } else {

                Intent(
                    googleMatterAction
                ).apply {

                    setPackage(
                        googlePlayServicesPackage
                    )
                }
            }

        try {

            startGoogleCommissioningTrace()

            googleStatus.text =
                "● COMMISSIONING LAUNCHED"

            googleStatus.setTextColor(
                orange
            )

            googleMatterLauncher.launch(
                intent
            )

        } catch (
            e: ActivityNotFoundException
        ) {

            stopGoogleCommissioningTrace()

            googleStatus.text =
                "● MATTER UI UNAVAILABLE"

            googleStatus.setTextColor(
                red
            )

        } catch (
            t: Throwable
        ) {

            stopGoogleCommissioningTrace()

            googleStatus.text =
                "● MATTER LAUNCH ERROR"

            googleStatus.setTextColor(
                red
            )
        }
    }

    private fun startGoogleCommissioningTrace() {

        stopGoogleCommissioningTrace()

        googleCommissioningStartedAt =
            System.currentTimeMillis()

        googleTraceHandler.postDelayed(
            googleTrace30,
            30000L
        )

        googleTraceHandler.postDelayed(
            googleTrace60,
            60000L
        )

        googleTraceHandler.postDelayed(
            googleTrace120,
            120000L
        )
    }

    private fun stopGoogleCommissioningTrace() {

        googleTraceHandler.removeCallbacks(
            googleTrace30
        )

        googleTraceHandler.removeCallbacks(
            googleTrace60
        )

        googleTraceHandler.removeCallbacks(
            googleTrace120
        )

        googleCommissioningStartedAt =
            0L
    }

    private fun testHomeAssistant() {

        val token =
            secureStore.getString(
                "ha_token"
            )

        if (token.isNullOrBlank()) {

            haStatus.text =
                "● TOKEN REQUIRED"

            haStatus.setTextColor(
                orange
            )

            return
        }

        haStatus.text =
            "● CONNECTING..."

        haStatus.setTextColor(
            orange
        )

        Thread {

            val result =
                haClient.testConnection(
                    token
                )

            runOnUiThread {

                if (result.success) {

                    haStatus.text =
                        "● CONNECTED — ${result.route}"

                    haStatus.setTextColor(
                        green
                    )

                    haDetails.text =
                        "API: HEALTHY\n" +
                            "Route: ${result.route}\n" +
                            "HTTP: ${result.httpCode}\n" +
                            "Token: Saved securely"

                    refreshMatterButton.isEnabled =
                        true

                    refreshMatterButton.alpha =
                        1f

                    discoverMatterDevices()

                } else {

                    haStatus.text =
                        "● CONNECTION FAILED"

                    haStatus.setTextColor(
                        red
                    )

                    haDetails.text =
                        result.message
                }
            }

        }.start()
    }

    private fun discoverMatterDevices() {

        val token =
            secureStore.getString(
                "ha_token"
            )

        if (token.isNullOrBlank()) {
            return
        }

        matterStatus.text =
            "● DISCOVERING..."

        matterStatus.setTextColor(
            orange
        )

        Thread {

            val result =
                matterClient.discover(
                    token
                )

            runOnUiThread {

                if (!result.success) {

                    matterStatus.text =
                        "● DISCOVERY FAILED"

                    matterStatus.setTextColor(
                        red
                    )

                    return@runOnUiThread
                }

                matterDevices =
                    result.devices

                matterStatus.text =
                    "● ${matterDevices.size} MATTER DEVICES"

                matterStatus.setTextColor(
                    green
                )

                populateMatterDeviceSpinner()
            }

        }.start()
    }

    private fun populateMatterDeviceSpinner() {

        if (matterDevices.isEmpty()) {

            matterDeviceSpinner.visibility =
                View.GONE

            return
        }

        val labels =
            matterDevices.map {

                val node =
                    if (
                        it.nodeId.isNullOrBlank()
                    ) {
                        ""
                    } else {
                        " • Node ${it.nodeId}"
                    }

                "${it.name} — ${it.availability}$node"
            }

        matterDeviceSpinner.adapter =
            darkSpinnerAdapter(
                labels
            )

        matterDeviceSpinner.visibility =
            View.VISIBLE

        matterDeviceSpinner.setSelection(
            0
        )
    }

    private fun showSelectedDevice(
        device:
            HomeAssistantMatterClient.MatterDeviceInfo
    ) {

        if (selectedDevice?.nodeId != device.nodeId && ::advancedDetails.isInitialized) {
            advancedDetails.text = "Read-only live attribute and discovery probes."
            matterServerStatus.text = "● READY"
            matterServerStatus.setTextColor(muted)
            matterServerDetails.text = "Run a diagnostic for this node."
        }
        selectedDevice =
            device

        selectedDeviceDetails.text =
            buildString {

                append(
                    "${device.name}\n"
                )

                append(
                    "HA status: ${device.availability}\n"
                )

                append(
                    "Matter Node ID: ${device.nodeId ?: "Unknown"}\n"
                )

                if (
                    !device.nodeIdHex.isNullOrBlank()
                ) {

                    append(
                        "Node hex: ${device.nodeIdHex}\n"
                    )
                }

                append(
                    "Entities: ${device.entities.size}"
                )
            }

        selectedDeviceDetails.visibility =
            View.VISIBLE

        populateEntitySpinner(
            device
        )

        val nodeId =
            device.nodeId
                ?.toLongOrNull()

        if (nodeId != null) {

            matterServerSection.visibility =
                View.VISIBLE

            watchSection.visibility =
                View.VISIBLE

            refreshWatchUi()

        } else {

            matterServerSection.visibility =
                View.GONE

            watchSection.visibility =
                View.GONE
        }
    }

    private fun populateEntitySpinner(
        device:
            HomeAssistantMatterClient.MatterDeviceInfo
    ) {

        if (device.entities.isEmpty()) {

            entityLabel.visibility =
                View.GONE

            matterEntitySpinner.visibility =
                View.GONE

            return
        }

        entityLabel.visibility =
            View.VISIBLE

        val labels =
            device.entities.map {

                "${it.entityId} — ${entityStatus(it.state)}"
            }

        matterEntitySpinner.adapter =
            darkSpinnerAdapter(
                labels
            )

        matterEntitySpinner.visibility =
            View.VISIBLE

        matterEntitySpinner.setSelection(
            0
        )
    }

    private fun entityStatus(
        state: String
    ): String {

        return when (state) {

            "unavailable" ->
                "OFFLINE"

            "unknown" ->
                "UNKNOWN"

            else ->
                "ONLINE"
        }
    }

    private fun showSelectedEntity(
        entity:
            HomeAssistantMatterClient.EntityInfo
    ) {

        val status =
            entityStatus(
                entity.state
            )

        selectedEntityDetails.text =
            "Entity:\n" +
                "${entity.entityId}\n\n" +
                "Status: $status\n" +
                "State: ${entity.state}"

        selectedEntityDetails.setTextColor(
            when (status) {

                "ONLINE" ->
                    green

                "OFFLINE" ->
                    red

                else ->
                    orange
            }
        )

        selectedEntityDetails.visibility =
            View.VISIBLE
    }

    private fun runAdvancedComparison(
        primary: HomeAssistantMatterClient.MatterDeviceInfo,
        reference: HomeAssistantMatterClient.MatterDeviceInfo?
    ) {
        val devices = listOfNotNull(primary, reference)
        val ids = devices.mapNotNull { it.nodeId?.toLongOrNull() }.toSet()
        if (ids.isEmpty()) return
        advancedButton.isEnabled = false
        compareButton.isEnabled = false
        advancedDetails.text = "Testing selected node(s). This may take up to two minutes…"
        val context = applicationContext
        val token = secureStore.getString("ha_token").orEmpty()
        Thread {
            val report = try {
                val mdns = AdvancedMatterDiagnostics.observeMdns(context, ids)
                val ha = AdvancedMatterDiagnostics.entitySnapshot(haLocalUrl, token,
                    devices.flatMap { it.entities }.map { it.entityId }.toSet())
                val probe = AdvancedMatterDiagnostics(matterServerUrl)
                buildString {
                    for (device in devices) {
                        val id = device.nodeId?.toLongOrNull() ?: continue
                        append("${device.name} • Node $id\n")
                        append("Phone mDNS: ${mdns[id]}\n")
                        append(probe.inspect(id))
                        append("\n")
                    }
                    append("HOME ASSISTANT ENTITY SNAPSHOT\n")
                    append("HA values may be cached; last_updated is not a live device read.\n")
                    append(ha)
                    append("\n\n")
                    append(probe.observeEvents(ids))
                }
            } catch (e: Exception) { "Deep diagnostic failed: ${e.javaClass.simpleName}" }
            runOnUiThread {
                advancedButton.isEnabled = true
                compareButton.isEnabled = true
                if (selectedDevice?.nodeId == primary.nodeId) advancedDetails.text = report
                else advancedDetails.text = "Selection changed. Run a new test."
            }
        }.start()
    }

    private fun runSelectedMatterServerDiagnostic() {

        val device =
            selectedDevice
                ?: return

        val nodeId =
            device.nodeId
                ?.toLongOrNull()
                ?: return

        matterServerStatus.text =
            "● TESTING NODE $nodeId..."

        matterServerStatus.setTextColor(
            orange
        )

        Thread {

            val result =
                directMatterClient.diagnoseNode(
                    nodeId = nodeId,
                    attempts = 2
                )

            runOnUiThread {

                // A result belongs to the node that was selected when testing began.
                if (selectedDevice?.nodeId?.toLongOrNull() != nodeId) return@runOnUiThread

                val anyPing =
                    result.pingResults
                        .values
                        .any {
                            it
                        }

                matterServerStatus.text =
                    when {

                        !result.success ->
                            "● DIAGNOSTIC ERROR"

                        result.nodeAvailable ==
                            true ->
                            "● NODE ONLINE"

                        result.nodeAvailable ==
                            false &&
                            anyPing ->
                            "● NETWORK OK • MATTER OFFLINE"

                        result.pingResults.isEmpty() || result.nodeAvailable == null ->
                            "● AVAILABILITY UNCONFIRMED"

                        else ->
                            "● NODE UNREACHABLE"
                    }

                matterServerStatus.setTextColor(
                    when {

                        !result.success -> red

                        result.nodeAvailable ==
                            true ->
                            green

                        result.nodeAvailable ==
                            false &&
                            anyPing ->
                            orange

                        result.pingResults.isEmpty() || result.nodeAvailable == null ->
                            orange

                        else ->
                            red
                    }
                )

                matterServerDetails.text =
                    buildString {

                        append(
                            "Node $nodeId\n"
                        )

                        append(
                            "Matter available: ${result.nodeAvailable}\n"
                        )

                        append(
                            "Last interview: ${result.lastInterview ?: "Unknown"}\n"
                        )
                        append("Server schema: ${result.schemaVersion ?: "Unknown"}\n")
                        append("Server SDK: ${result.serverSdkVersion ?: "Unknown"}\n")
                        append("Commissioned: ${result.commissioned ?: "Unknown"}\n\n")
                        append("CACHED MATTER FABRIC INFORMATION\n")
                        for (label in listOf("Commissioned fabrics", "Supported fabrics", "Current fabric index")) {
                            append("$label: ${result.cachedFabricAttributes[label] ?: "Not exposed"}\n")
                        }
                        append("Cached attributes do not confirm a live secure session.\n\n")

                        append(
                            "Known addresses:\n"
                        )

                        for (
                            address in result.addresses
                        ) {

                            append(
                                "• $address\n"
                            )
                        }

                        append(
                            "\nPing results:\n"
                        )

                        if (result.pingResults.isEmpty()) append("No ping results returned.\n")

                        for (
                            entry in result.pingResults
                        ) {

                            append(
                                if (entry.value) {
                                    "✓ "
                                } else {
                                    "✗ "
                                }
                            )

                            append(
                                "${entry.key}\n"
                            )
                        }

                        append(
                            "\nDIAGNOSIS\n"
                        )

                        append(
                            result.conclusion
                        )
                        result.error?.let { append("\nError: $it") }
                    }
            }

        }.start()
    }

    private fun startSelectedWatch() {

        if (
            Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) !=
            PackageManager.PERMISSION_GRANTED
        ) {

            notificationPermissionLauncher.launch(
                Manifest.permission.POST_NOTIFICATIONS
            )

            return
        }

        startSelectedWatchNow()
    }

    private fun startSelectedWatchNow() {

        val device =
            selectedDevice
                ?: return

        val nodeId =
            device.nodeId
                ?.toLongOrNull()
                ?: return

        val intervalPosition =
            watchIntervalSpinner
                .selectedItemPosition
                .coerceIn(
                    watchIntervalValues.indices
                )

        val interval =
            watchIntervalValues[
                intervalPosition
            ]

        val intent =
            Intent(
                this,
                MatterWatchService::class.java
            ).apply {

                action =
                    MatterWatchService.ACTION_START

                putExtra(
                    MatterWatchService.EXTRA_NODE_ID,
                    nodeId
                )

                putExtra(
                    MatterWatchService.EXTRA_DEVICE_NAME,
                    device.name
                )

                putExtra(
                    MatterWatchService.EXTRA_INTERVAL_MS,
                    interval
                )
                putStringArrayListExtra(MatterWatchService.EXTRA_ENTITY_IDS,
                    ArrayList(device.entities.map { it.entityId }))
            }

        ContextCompat.startForegroundService(
            this,
            intent
        )

        uiHandler.postDelayed(
            {
                refreshWatchUi()
            },
            500L
        )
    }

    private fun stopCurrentWatch() {

        val intent =
            Intent(
                this,
                MatterWatchService::class.java
            ).apply {

                action =
                    MatterWatchService.ACTION_STOP
            }

        startService(
            intent
        )

        uiHandler.postDelayed(
            {
                refreshWatchUi()
            },
            500L
        )
    }

    private fun refreshWatchUi() {

        if (!::watchStatus.isInitialized) {
            return
        }

        val snapshot =
            watchStore.snapshot()

        if (snapshot.nodeId <= 0L) {

            watchStatus.text =
                "● READY"

            watchStatus.setTextColor(
                muted
            )

            watchDetails.text =
                "Select a Matter node and start monitoring."

            startWatchButton.visibility =
                View.VISIBLE

            stopWatchButton.visibility =
                View.GONE

            return
        }

        if (snapshot.active) {

            watchStatus.text =
                when (snapshot.observedState) {

                    "online" ->
                        "● WATCHING • NODE ONLINE"

                    "offline" ->
                        "● WATCHING • NODE OFFLINE"

                    else ->
                        "● WATCHING • STATUS UNCONFIRMED"
                }

            watchStatus.setTextColor(
                when (snapshot.observedState) {

                    "online" ->
                        green

                    "offline" ->
                        red

                    else ->
                        orange
                }
            )

            startWatchButton.visibility =
                View.GONE

            stopWatchButton.visibility =
                View.VISIBLE

        } else {

            watchStatus.text =
                "● WATCH STOPPED"

            watchStatus.setTextColor(
                muted
            )

            startWatchButton.visibility =
                View.VISIBLE

            stopWatchButton.visibility =
                View.GONE
        }

        watchDetails.text =
            buildString {

                append(
                    "Watching: ${snapshot.deviceName}\n"
                )

                append(
                    "Node: ${snapshot.nodeId}\n"
                )

                append(
                    "Interval: ${snapshot.intervalMs / 60000} min\n"
                )

                append(
                    "Checks: ${snapshot.checks}\n\n"
                )

                append(
                    "Last confirmed Matter state: ${snapshot.nodeState.uppercase()}\n"
                )

                append(
                    "Latest Matter observation: ${snapshot.observedState.uppercase()}\n"
                )

                append("Ping: ${snapshot.pingState.uppercase()}\n")
                append("${snapshot.observation}\n\n")
                append("Matter online → offline transitions: ${snapshot.failures}\n")
                append("Matter recoveries: ${snapshot.recoveries}\n")
                append("Matter offline / ping reachable checks: ${snapshot.offlineReachableChecks}\n")
                append("Unconfirmed checks: ${snapshot.unconfirmedChecks}\n\n")

                if (snapshot.startedAt > 0) {

                    append(
                        "Watch started: ${formatTime(snapshot.startedAt)}\n"
                    )
                }

                if (snapshot.lastCheck > 0) {

                    append(
                        "Last check: ${formatTime(snapshot.lastCheck)}\n"
                    )
                }

                if (snapshot.lastOnline > 0) {

                    append(
                        "Last Matter online: ${formatTime(snapshot.lastOnline)}\n"
                    )
                }

                if (snapshot.lastSuccessfulPing > 0) {

                    append(
                        "Last successful ping: " +
                            "${formatTime(snapshot.lastSuccessfulPing)}\n"
                    )
                }

                if (snapshot.lastRecovery > 0) {
                    append("Last Matter recovery: ${formatTime(snapshot.lastRecovery)}\n")
                }

                if (snapshot.offlineSince > 0) {

                    append(
                        "First observed offline: ${formatTime(snapshot.offlineSince)}\n"
                    )

                    append(
                        "Time since first offline observation: " +
                            formatDuration(
                                System.currentTimeMillis() -
                                    snapshot.offlineSince
                            ) +
                            "\n"
                    )
                }

                if (snapshot.lastFailureAfterMs > 0) {

                    append(
                        "Last failure after: " +
                            formatDuration(
                                snapshot.lastFailureAfterMs
                            ) +
                            "\n"
                    )
                }

                if (snapshot.lastInterview.isNotBlank()) {

                    append(
                        "Last interview: ${snapshot.lastInterview}\n"
                    )
                }

                if (snapshot.addresses.isNotBlank()) {

                    append(
                        "\nKnown Matter addresses:\n" +
                            "${snapshot.addresses}\n"
                    )
                }

                val entitySample = watchStore.entitySample()
                if (entitySample.isNotBlank()) append("\nLATEST HA ENTITY SAMPLE\n$entitySample\n")
                if (snapshot.history.isNotEmpty()) {
                    append("\nRecent observation changes:\n")
                    snapshot.history.takeLast(12).asReversed().forEach { entry ->
                        val parts = entry.split("|", limit = 2)
                        val whenMs = parts.firstOrNull()?.toLongOrNull()
                        if (whenMs != null && parts.size == 2) {
                            append("${formatTime(whenMs)} • ${parts[1]}\n")
                        }
                    }
                }
                if (snapshot.error.isNotBlank()) append("\nLast diagnostic error: ${snapshot.error}\n")

                if (snapshot.conclusion.isNotBlank()) {

                    append(
                        "\nLast diagnosis:\n" +
                            snapshot.conclusion
                    )
                }
            }
    }

    private fun versionAtLeast(
        version: String,
        requiredMajor: Int,
        requiredMinor: Int,
        requiredPatch: Int
    ): Boolean? {

        val match =
            Regex(
                """(\d+)\.(\d+)\.(\d+)"""
            ).find(
                version
            ) ?: return null

        val major =
            match.groupValues[1]
                .toIntOrNull()
                ?: return null

        val minor =
            match.groupValues[2]
                .toIntOrNull()
                ?: return null

        val patch =
            match.groupValues[3]
                .toIntOrNull()
                ?: return null

        return when {

            major > requiredMajor ->
                true

            major < requiredMajor ->
                false

            minor > requiredMinor ->
                true

            minor < requiredMinor ->
                false

            else ->
                patch >= requiredPatch
        }
    }

    private fun formatTime(
        value: Long
    ): String {

        return SimpleDateFormat(
            "dd MMM yyyy HH:mm:ss",
            Locale.getDefault()
        ).format(
            Date(value)
        )
    }

    private fun formatDuration(
        milliseconds: Long
    ): String {

        val totalMinutes =
            milliseconds
                .coerceAtLeast(
                    0L
                ) / 60000L

        val days =
            totalMinutes / 1440L

        val hours =
            (
                totalMinutes %
                    1440L
                ) / 60L

        val minutes =
            totalMinutes % 60L

        return buildString {

            if (days > 0) {
                append("${days}d ")
            }

            if (
                hours > 0 ||
                days > 0
            ) {
                append("${hours}h ")
            }

            append("${minutes}m")
        }
    }

    private fun formatDurationPrecise(
        milliseconds: Long
    ): String {

        val totalSeconds =
            milliseconds / 1000L

        return "${totalSeconds / 60L}m ${totalSeconds % 60L}s"
    }

    private fun log(
        message: String
    ) {

        AppLog.add(
            this,
            message
        )
    }

    private fun darkSpinnerAdapter(
        items: List<String>
    ): ArrayAdapter<String> {

        return object :
            ArrayAdapter<String>(
                this,
                android.R.layout.simple_spinner_item,
                items
            ) {

            override fun getView(
                position: Int,
                convertView: View?,
                parent: ViewGroup
            ): View {

                val view =
                    super.getView(
                        position,
                        convertView,
                        parent
                    ) as TextView

                view.setTextColor(
                    white
                )

                view.setBackgroundColor(
                    card2
                )

                view.setPadding(
                    dp(12),
                    dp(14),
                    dp(12),
                    dp(14)
                )

                return view
            }

            override fun getDropDownView(
                position: Int,
                convertView: View?,
                parent: ViewGroup
            ): View {

                val view =
                    super.getDropDownView(
                        position,
                        convertView,
                        parent
                    ) as TextView

                view.setTextColor(
                    white
                )

                view.setBackgroundColor(
                    card2
                )

                view.setPadding(
                    dp(14),
                    dp(14),
                    dp(14),
                    dp(14)
                )

                return view
            }
        }
    }

    private fun cardView():
        MaterialCardView {

        return MaterialCardView(
            this
        ).apply {

            radius =
                dp(20).toFloat()

            cardElevation =
                dp(3).toFloat()

            setCardBackgroundColor(
                card
            )
        }
    }

    private fun verticalContainer():
        LinearLayout {

        return LinearLayout(
            this
        ).apply {

            orientation =
                LinearLayout.VERTICAL

            setPadding(
                dp(18),
                dp(18),
                dp(18),
                dp(18)
            )
        }
    }

    private fun sectionTitle(
        text: String
    ): TextView {

        return TextView(
            this
        ).apply {

            this.text =
                text

            textSize =
                12f

            setTextColor(
                teal
            )

            setTypeface(
                null,
                Typeface.BOLD
            )

            letterSpacing =
                0.08f
        }
    }

    private fun littleLabel(
        text: String
    ): TextView {

        return TextView(
            this
        ).apply {

            this.text =
                text

            textSize =
                11f

            setTextColor(
                teal
            )

            setTypeface(
                null,
                Typeface.BOLD
            )

            setPadding(
                0,
                dp(4),
                0,
                dp(5)
            )
        }
    }

    private fun statusText(
        text: String,
        colour: Int
    ): TextView {

        return TextView(
            this
        ).apply {

            this.text =
                text

            textSize =
                16f

            setTextColor(
                colour
            )

            setTypeface(
                null,
                Typeface.BOLD
            )

            setPadding(
                0,
                dp(8),
                0,
                dp(8)
            )
        }
    }

    private fun normalText(
        text: String
    ): TextView {

        return TextView(
            this
        ).apply {

            this.text =
                text

            textSize =
                14f

            setTextColor(
                muted
            )

            setTextIsSelectable(
                true
            )

            setPadding(
                0,
                dp(4),
                0,
                dp(12)
            )
        }
    }

    private fun inputWrapper(
        hintText: String
    ): TextInputLayout {

        return TextInputLayout(
            this
        ).apply {

            hint =
                hintText

            boxBackgroundMode =
                TextInputLayout.BOX_BACKGROUND_OUTLINE

            boxBackgroundColor =
                card2

            setBoxCornerRadii(
                dp(14).toFloat(),
                dp(14).toFloat(),
                dp(14).toFloat(),
                dp(14).toFloat()
            )

            boxStrokeColor =
                teal
        }
    }

    private fun primaryButton(
        label: String
    ): MaterialButton {

        return MaterialButton(
            this
        ).apply {

            text =
                label

            setTextColor(
                Color.BLACK
            )

            setBackgroundColor(
                teal
            )

            cornerRadius =
                dp(14)

            isAllCaps =
                false
        }
    }

    private fun secondaryButton(
        label: String
    ): MaterialButton {

        return MaterialButton(
            this
        ).apply {

            text =
                label

            setTextColor(
                white
            )

            setBackgroundColor(
                blue
            )

            cornerRadius =
                dp(14)

            isAllCaps =
                false
        }
    }

    private fun roundedBackground(
        colour: Int,
        radius: Int
    ): android.graphics.drawable.GradientDrawable {

        return android.graphics.drawable
            .GradientDrawable()
            .apply {

                setColor(
                    colour
                )

                cornerRadius =
                    dp(radius).toFloat()
            }
    }

    private fun spacer(
        layout: LinearLayout,
        height: Int
    ) {

        layout.addView(
            View(this).apply {

                layoutParams =
                    LinearLayout.LayoutParams(
                        1,
                        dp(height)
                    )
            }
        )
    }

    private fun dp(
        value: Int
    ): Int {

        return (
            value *
                resources.displayMetrics.density
            ).toInt()
    }
}