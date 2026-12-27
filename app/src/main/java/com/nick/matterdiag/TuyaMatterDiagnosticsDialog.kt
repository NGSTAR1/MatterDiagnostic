package com.nick.matterdiag

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView

import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

import com.thingclips.smart.home.sdk.ThingHomeSdk
import com.thingclips.smart.home.sdk.bean.HomeBean
import com.thingclips.smart.home.sdk.callback.IThingGetHomeListCallback
import com.thingclips.smart.home.sdk.callback.IThingHomeResultCallback
import com.thingclips.smart.sdk.api.IResultCallback
import com.thingclips.smart.sdk.api.IThingMatterMultipleFabricDevice
import com.thingclips.smart.sdk.api.IThingMultipleFabricCallback
import com.thingclips.smart.sdk.bean.DeviceBean

import dalvik.system.DexFile

import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.lang.reflect.Proxy

class TuyaMatterDiagnosticsDialog(
    private val activity: AppCompatActivity
) {

    // =====================================================
    // COLOURS
    // =====================================================

    private val bg =
        Color.rgb(13, 18, 28)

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

    // =====================================================
    // DATA
    // =====================================================

    private data class HomeState(
        val summary: HomeBean,
        var detail: HomeBean? = null,
        var detailLoaded: Boolean = false,
        var detailError: String = ""
    )

    private val homes =
        mutableListOf<HomeState>()

    private var selectedHome:
        HomeState? =
        null

    /*
     * Important:
     *
     * We deliberately show ALL Tuya devices here rather
     * than filtering only DeviceBean.isMatter == true.
     *
     * That lets us:
     *
     * 1. Add the MOES bulb normally through Tuya Wi-Fi.
     * 2. See how Tuya classifies it.
     * 3. Attempt the Matter multi-fabric API anyway.
     * 4. Capture the exact Tuya failure if the Matter flag
     *    or sharing capability is broken.
     */
    private var tuyaDevices:
        List<DeviceBean> =
        emptyList()

    private var selectedDevice:
        DeviceBean? =
        null

    private var pairingTargetHomeId =
        0L

    // =====================================================
    // ACTIVATOR REFLECTION
    // =====================================================

    private var activatorManagerClass:
        Class<*>? =
        null

    private var activatorListenerClass:
        Class<*>? =
        null

    private var activatorManagerInstance:
        Any? =
        null

    private var activatorListenerProxy:
        Any? =
        null

    private val mainHandler =
        Handler(
            Looper.getMainLooper()
        )

    // =====================================================
    // CURRENT HOME
    // =====================================================

    private val cachedHomeId: Long
        get() =
            activity
                .getSharedPreferences(
                    "matter_diag",
                    AppCompatActivity.MODE_PRIVATE
                )
                .getLong(
                    "home_id",
                    0L
                )

    // =====================================================
    // UI
    // =====================================================

    private lateinit var dialog:
        Dialog

    private lateinit var status:
        TextView

    private lateinit var homeSpinner:
        Spinner

    private lateinit var homeDetails:
        TextView

    private lateinit var wifiPairingStatus:
        TextView

    private lateinit var addWifiDeviceButton:
        Button

    private lateinit var deleteDuplicateButton:
        Button

    private lateinit var deviceSpinner:
        Spinner

    private lateinit var deviceDetails:
        TextView

    private lateinit var shareStatus:
        TextView

    private lateinit var testShareButton:
        Button

    // =====================================================
    // SHOW
    // =====================================================

    fun show() {

        dialog =
            Dialog(
                activity
            )

        dialog.requestWindowFeature(
            Window.FEATURE_NO_TITLE
        )

        val root =
            LinearLayout(
                activity
            ).apply {

                orientation =
                    LinearLayout.VERTICAL

                setPadding(
                    dp(18),
                    dp(18),
                    dp(18),
                    dp(28)
                )

                setBackgroundColor(
                    bg
                )
            }

        val scroll =
            ScrollView(
                activity
            ).apply {

                setBackgroundColor(
                    bg
                )

                isFillViewport =
                    true

                addView(
                    root
                )
            }

        // =================================================
        // HEADER
        // =================================================

        root.addView(
            TextView(activity).apply {

                text =
                    "Tuya Matter Diagnostic"

                textSize =
                    25f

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
            TextView(activity).apply {

                text =
                    "Tuya Wi-Fi pairing • Matter fabrics • home inspection"

                textSize =
                    13f

                setTextColor(
                    muted
                )
            }
        )

        spacer(
            root,
            18
        )

        status =
            statusText(
                "● LOADING TUYA HOMES...",
                orange
            )

        root.addView(
            status
        )

        // =================================================
        // HOME
        // =================================================

        root.addView(
            sectionTitle(
                "TUYA HOME"
            )
        )

        homeSpinner =
            Spinner(
                activity
            ).apply {

                background =
                    roundedBackground(
                        card2,
                        12
                    )
            }

        root.addView(
            homeSpinner
        )

        spacer(
            root,
            10
        )

        homeDetails =
            bodyText(
                "Loading home details..."
            )

        root.addView(
            homeDetails
        )

        // =================================================
        // WIFI PAIRING
        // =================================================

        spacer(
            root,
            10
        )

        root.addView(
            sectionTitle(
                "ADD TEST DEVICE"
            )
        )

        wifiPairingStatus =
            bodyText(
                "For this test, add the MOES bulb using Tuya's normal Wi-Fi pairing path.\n\n" +
                    "Do NOT scan the Matter QR code. Use the normal Wi-Fi / EZ / AP setup."
            )

        root.addView(
            wifiPairingStatus
        )

        addWifiDeviceButton =
            Button(
                activity
            ).apply {

                text =
                    "ADD DEVICE VIA TUYA WI-FI"

                setTextColor(
                    Color.BLACK
                )

                setBackgroundColor(
                    teal
                )
            }

        root.addView(
            addWifiDeviceButton
        )

        spacer(
            root,
            12
        )

        deleteDuplicateButton =
            Button(
                activity
            ).apply {

                text =
                    "CHECKING DUPLICATE HOME..."

                setTextColor(
                    white
                )

                setBackgroundColor(
                    card2
                )

                isEnabled =
                    false

                alpha =
                    0.45f
            }

        root.addView(
            deleteDuplicateButton
        )

        spacer(
            root,
            22
        )

        // =================================================
        // DEVICE
        // =================================================

        root.addView(
            sectionTitle(
                "TUYA DEVICE"
            )
        )

        deviceSpinner =
            Spinner(
                activity
            ).apply {

                background =
                    roundedBackground(
                        card2,
                        12
                    )

                visibility =
                    View.GONE
            }

        root.addView(
            deviceSpinner
        )

        spacer(
            root,
            10
        )

        deviceDetails =
            bodyText(
                "No devices have been loaded."
            )

        root.addView(
            deviceDetails
        )

        testShareButton =
            Button(
                activity
            ).apply {

                text =
                    "TEST MATTER SHARE"

                setTextColor(
                    Color.BLACK
                )

                setBackgroundColor(
                    teal
                )

                isEnabled =
                    false

                alpha =
                    0.45f
            }

        root.addView(
            testShareButton
        )

        spacer(
            root,
            14
        )

        shareStatus =
            bodyText(
                "No Matter share test has been run yet."
            )

        root.addView(
            shareStatus
        )

        spacer(
            root,
            22
        )

        // =================================================
        // REFRESH
        // =================================================

        val refresh =
            Button(
                activity
            ).apply {

                text =
                    "REFRESH TUYA DATA"

                setTextColor(
                    white
                )

                setBackgroundColor(
                    blue
                )
            }

        root.addView(
            refresh
        )

        spacer(
            root,
            8
        )

        val close =
            Button(
                activity
            ).apply {

                text =
                    "CLOSE"

                setTextColor(
                    muted
                )

                setBackgroundColor(
                    card2
                )
            }

        root.addView(
            close
        )

        // =================================================
        // HOME LISTENER
        // =================================================

        homeSpinner.onItemSelectedListener =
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
                        homes.indices
                    ) {

                        return
                    }

                    selectedHome =
                        homes[position]

                    refreshSelectedHomeUi()
                }

                override fun onNothingSelected(
                    parent: AdapterView<*>?
                ) {
                }
            }

        // =================================================
        // DEVICE LISTENER
        // =================================================

        deviceSpinner.onItemSelectedListener =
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
                        tuyaDevices.indices
                    ) {

                        return
                    }

                    selectedDevice =
                        tuyaDevices[position]

                    refreshSelectedDeviceUi()
                }

                override fun onNothingSelected(
                    parent: AdapterView<*>?
                ) {
                }
            }

        // =================================================
        // BUTTONS
        // =================================================

        addWifiDeviceButton.setOnClickListener {

            if (TuyaPermissions.ensure(activity)) openTuyaWifiPairing()
        }

        testShareButton.setOnClickListener {

            runMatterShareTest()
        }

        deleteDuplicateButton.setOnClickListener {

            confirmDeleteDuplicate()
        }

        refresh.setOnClickListener {

            loadHomes()
        }

        close.setOnClickListener {

            dialog.dismiss()
        }

        // =================================================
        // DIALOG
        // =================================================

        dialog.setContentView(
            scroll
        )

        dialog.setOnDismissListener {

            detachActivatorListener()
        }

        dialog.window?.apply {

            setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )

            setBackgroundDrawableResource(
                android.R.color.transparent
            )
        }

        dialog.show()

        dialog.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )

        loadHomes()
    }

    // =====================================================
    // LOAD HOMES
    // =====================================================

    private fun loadHomes() {

        homes.clear()

        tuyaDevices =
            emptyList()

        selectedDevice =
            null

        selectedHome =
            null

        status.text =
            "● LOADING TUYA HOMES..."

        status.setTextColor(
            orange
        )

        homeDetails.text =
            "Querying Tuya Cloud..."

        deviceSpinner.visibility =
            View.GONE

        testShareButton.isEnabled =
            false

        testShareButton.alpha =
            0.45f

        deleteDuplicateButton.isEnabled =
            false

        deleteDuplicateButton.alpha =
            0.45f

        ThingHomeSdk
            .getHomeManagerInstance()
            .queryHomeList(
                object :
                    IThingGetHomeListCallback {

                    override fun onSuccess(
                        homeBeans:
                            MutableList<HomeBean>?
                    ) {

                        activity.runOnUiThread {

                            val list =
                                homeBeans.orEmpty()

                            if (
                                list.isEmpty()
                            ) {

                                status.text =
                                    "● NO TUYA HOMES"

                                status.setTextColor(
                                    red
                                )

                                homeDetails.text =
                                    "The logged-in Tuya account returned no homes."

                                return@runOnUiThread
                            }

                            homes.addAll(
                                list.map {

                                    HomeState(
                                        summary = it
                                    )
                                }
                            )

                            log(
                                "TUYA MATTER: loading details for ${homes.size} homes."
                            )

                            loadAllHomeDetails()
                        }
                    }

                    override fun onError(
                        errorCode: String?,
                        error: String?
                    ) {

                        activity.runOnUiThread {

                            status.text =
                                "● HOME QUERY FAILED"

                            status.setTextColor(
                                red
                            )

                            homeDetails.text =
                                "Code: ${errorCode ?: "(none)"}\n" +
                                    "Message: ${error ?: "(none)"}"

                            log(
                                "TUYA HOME QUERY ERROR: " +
                                    "${errorCode ?: "(none)"} " +
                                    "${error ?: "(none)"}"
                            )
                        }
                    }
                }
            )
    }

    // =====================================================
    // HOME DETAILS
    // =====================================================

    private fun loadAllHomeDetails() {

        if (
            homes.isEmpty()
        ) {

            return
        }

        var remaining =
            homes.size

        for (
            state in homes
        ) {

            val homeId =
                state.summary.homeId

            ThingHomeSdk
                .newHomeInstance(
                    homeId
                )
                .getHomeDetail(
                    object :
                        IThingHomeResultCallback {

                        override fun onSuccess(
                            bean: HomeBean?
                        ) {

                            activity.runOnUiThread {

                                if (
                                    bean != null
                                ) {

                                    state.detail =
                                        bean

                                    state.detailLoaded =
                                        true

                                    state.detailError =
                                        ""

                                } else {

                                    state.detailLoaded =
                                        false

                                    state.detailError =
                                        "Tuya returned a null home detail."
                                }

                                remaining--

                                if (
                                    remaining == 0
                                ) {

                                    finishHomeLoading()
                                }
                            }
                        }

                        override fun onError(
                            errorCode: String?,
                            errorMsg: String?
                        ) {

                            activity.runOnUiThread {

                                state.detailLoaded =
                                    false

                                state.detailError =
                                    "${errorCode ?: "(none)"}: " +
                                        "${errorMsg ?: "(none)"}"

                                remaining--

                                if (
                                    remaining == 0
                                ) {

                                    finishHomeLoading()
                                }
                            }
                        }
                    }
                )
        }
    }

    // =====================================================
    // HOME LOAD COMPLETE
    // =====================================================

    private fun finishHomeLoading() {

        status.text =
            "● TUYA HOME DETAILS LOADED"

        status.setTextColor(
            green
        )

        val labels =
            homes.map {

                val bean =
                    it.detail
                        ?: it.summary

                val current =
                    if (
                        bean.homeId ==
                        cachedHomeId
                    ) {

                        " • CURRENT"

                    } else {

                        ""
                    }

                val count =
                    if (
                        it.detailLoaded
                    ) {

                        " • ${bean.deviceList?.size ?: 0} devices"

                    } else {

                        " • detail error"
                    }

                "${bean.name} — ${bean.homeId}$count$current"
            }

        homeSpinner.adapter =
            darkSpinnerAdapter(
                labels
            )

        var selection =
            homes.indexOfFirst {

                it.summary.homeId ==
                    cachedHomeId
            }

        if (
            selection < 0
        ) {

            selection =
                0
        }

        homeSpinner.setSelection(
            selection
        )

        updateDuplicateDeleteButton()

        logHomeInventory()
    }

    // =====================================================
    // HOME UI
    // =====================================================

    private fun refreshSelectedHomeUi() {

        val state =
            selectedHome
                ?: return

        pairingTargetHomeId =
            state.summary.homeId

        if (
            !state.detailLoaded
        ) {

            homeDetails.text =
                "Home: ${state.summary.name}\n" +
                    "Home ID: ${state.summary.homeId}\n\n" +
                    "DETAIL QUERY FAILED\n" +
                    state.detailError

            tuyaDevices =
                emptyList()

            deviceSpinner.visibility =
                View.GONE

            testShareButton.isEnabled =
                false

            testShareButton.alpha =
                0.45f

            updateDuplicateDeleteButton()

            return
        }

        val bean =
            state.detail
                ?: return

        val devices =
            bean.deviceList.orEmpty()

        val sharedDevices =
            bean.sharedDeviceList.orEmpty()

        val groups =
            bean.groupList.orEmpty()

        val sharedGroups =
            bean.sharedGroupList.orEmpty()

        val mesh =
            bean.meshList.orEmpty()

        val sigMesh =
            bean.sigMeshList.orEmpty()

        val matterCount =
            devices.count {

                safeMatter(
                    it
                )
            }

        homeDetails.text =
            buildString {

                append(
                    "Home: ${bean.name}\n"
                )

                append(
                    "Home ID: ${bean.homeId}\n"
                )

                append(
                    "App current home: "
                )

                append(
                    if (
                        bean.homeId ==
                        cachedHomeId
                    ) {
                        "YES"
                    } else {
                        "NO"
                    }
                )

                append(
                    "\n\nDevices: ${devices.size}"
                )

                append(
                    "\nMatter devices: $matterCount"
                )

                append(
                    "\nShared devices: ${sharedDevices.size}"
                )

                append(
                    "\nGroups: ${groups.size}"
                )

                append(
                    "\nShared groups: ${sharedGroups.size}"
                )

                append(
                    "\nMesh networks: ${mesh.size}"
                )

                append(
                    "\nSIG mesh networks: ${sigMesh.size}"
                )
            }

        wifiPairingStatus.text =
            "Pairing target home:\n" +
                "${bean.name} — ${bean.homeId}\n\n" +
                "Use Tuya's normal Wi-Fi / EZ / AP pairing route. " +
                "Do not scan the Matter QR code for this test."

        /*
         * Show every normal device in the home.
         */
        tuyaDevices =
            devices

        if (
            tuyaDevices.isEmpty()
        ) {

            selectedDevice =
                null

            deviceSpinner.visibility =
                View.GONE

            deviceDetails.text =
                "No devices were found in this home.\n\n" +
                    "Tap ADD DEVICE VIA TUYA WI-FI above."

            testShareButton.isEnabled =
                false

            testShareButton.alpha =
                0.45f

        } else {

            val labels =
                tuyaDevices.map {

                    buildString {

                        append(
                            it.name
                        )

                        append(
                            " — "
                        )

                        append(
                            if (
                                safeOnline(
                                    it
                                )
                            ) {
                                "ONLINE"
                            } else {
                                "OFFLINE"
                            }
                        )

                        append(
                            " — "
                        )

                        append(
                            if (
                                safeMatter(
                                    it
                                )
                            ) {
                                "MATTER"
                            } else {
                                "NOT FLAGGED MATTER"
                            }
                        )
                    }
                }

            deviceSpinner.adapter =
                darkSpinnerAdapter(
                    labels
                )

            deviceSpinner.visibility =
                View.VISIBLE

            selectedDevice =
                tuyaDevices.first()

            deviceSpinner.setSelection(
                0
            )

            testShareButton.isEnabled =
                true

            testShareButton.alpha =
                1f

            refreshSelectedDeviceUi()
        }

        updateDuplicateDeleteButton()
    }

    // =====================================================
    // DEVICE UI
    // =====================================================

    private fun refreshSelectedDeviceUi() {

        val device =
            selectedDevice
                ?: return

        val matter =
            safeMatter(
                device
            )

        val thingMatter =
            try {

                device.isThingMatter

            } catch (
                t: Throwable
            ) {

                false
            }

        val thirdPartyMatter =
            try {

                device.isTripartiteMatter

            } catch (
                t: Throwable
            ) {

                false
            }

        val cloudOnline =
            try {

                device.isCloudOnline

            } catch (
                t: Throwable
            ) {

                false
            }

        deviceDetails.text =
            buildString {

                append(
                    "Name: ${device.name}\n"
                )

                append(
                    "Device ID: ${device.devId}\n"
                )

                append(
                    "Product ID: ${device.productId ?: "(unknown)"}\n\n"
                )

                append(
                    "Matter flag: $matter\n"
                )

                append(
                    "Tuya Matter: $thingMatter\n"
                )

                append(
                    "Third-party Matter: $thirdPartyMatter\n"
                )

                append(
                    "Overall online: ${safeOnline(device)}\n"
                )

                append(
                    "Cloud online: $cloudOnline"
                )
            }

        shareStatus.text =
            if (
                matter
            ) {

                "Ready to test the Matter communication pipeline and sharing window."

            } else {

                "⚠ Tuya currently does NOT flag this DeviceBean as Matter.\n\n" +
                    "We can still call the multi-fabric sharing API. " +
                    "If Tuya rejects it, the exact exception/error is useful."
            }

        shareStatus.setTextColor(
            if (
                matter
            ) {
                muted
            } else {
                orange
            }
        )
    }

    // =====================================================
    // OPEN TUYA WIFI PAIRING
    // =====================================================

    private fun openTuyaWifiPairing() {

        val state =
            selectedHome

        if (
            state == null
        ) {

            wifiPairingStatus.text =
                "● Select a Tuya home first."

            wifiPairingStatus.setTextColor(
                red
            )

            return
        }

        val homeId =
            state.summary.homeId

        pairingTargetHomeId =
            homeId

        addWifiDeviceButton.isEnabled =
            false

        addWifiDeviceButton.alpha =
            0.45f

        wifiPairingStatus.text =
            "● LOCATING TUYA DEVICE PAIRING BIZBUNDLE...\n\n" +
                "Target Home ID: $homeId"

        wifiPairingStatus.setTextColor(
            orange
        )

        /*
         * Do the class scan off the main thread.
         */
        Thread {

            val managerClass =
                findRuntimeClass(
                    simpleName =
                        "ThingDeviceActivatorManager"
                )

            val listenerClass =
                findRuntimeClass(
                    simpleName =
                        "IThingDeviceActiveListener"
                )

            activity.runOnUiThread {

                addWifiDeviceButton.isEnabled =
                    true

                addWifiDeviceButton.alpha =
                    1f

                if (
                    managerClass == null
                ) {

                    wifiPairingStatus.text =
                        "● TUYA PAIRING BIZBUNDLE CLASS NOT FOUND\n\n" +
                            "ThingDeviceActivatorManager was not found in the installed APK.\n\n" +
                            "The diagnostics screen itself still works, but the pairing UI dependency " +
                            "is not available at runtime."

                    wifiPairingStatus.setTextColor(
                        red
                    )

                    log(
                        "TUYA WIFI PAIRING: ThingDeviceActivatorManager not found."
                    )

                    return@runOnUiThread
                }

                activatorManagerClass =
                    managerClass

                activatorListenerClass =
                    listenerClass

                launchActivatorManager(
                    managerClass,
                    listenerClass,
                    homeId
                )
            }

        }.start()
    }

    // =====================================================
    // LAUNCH BIZBUNDLE
    // =====================================================

    private fun launchActivatorManager(
        managerClass: Class<*>,
        listenerClass: Class<*>?,
        homeId: Long
    ) {

        try {

            val manager =
                getManagerInstance(
                    managerClass
                )

            activatorManagerInstance =
                manager

            if (
                manager == null
            ) {

                wifiPairingStatus.text =
                    "● PAIRING MANAGER INSTANCE NOT FOUND\n\n" +
                        "Class:\n${managerClass.name}"

                wifiPairingStatus.setTextColor(
                    red
                )

                log(
                    "TUYA WIFI PAIRING: unable to obtain manager INSTANCE from ${managerClass.name}"
                )

                return
            }

            /*
             * Register callback first if this SDK exposes it.
             */
            if (
                listenerClass != null
            ) {

                attachActivatorListener(
                    managerClass,
                    manager,
                    listenerClass
                )
            }

            /*
             * Different BizBundle versions expose the selected
             * home in slightly different ways.
             *
             * Try safe/common setter names if present.
             */
            setActivatorHomeIfSupported(
                managerClass,
                manager,
                homeId
            )

            val methods =
                managerClass.methods
                    .filter {

                        it.name ==
                            "startDeviceActiveAction"
                    }

            if (
                methods.isEmpty()
            ) {

                wifiPairingStatus.text =
                    "● PAIRING ENTRY POINT NOT FOUND\n\n" +
                        "Found manager:\n${managerClass.name}\n\n" +
                        "But startDeviceActiveAction() was not exposed."

                wifiPairingStatus.setTextColor(
                    red
                )

                log(
                    "TUYA WIFI PAIRING: no startDeviceActiveAction methods on ${managerClass.name}"
                )

                return
            }

            /*
             * Prefer an overload accepting Activity + Home ID.
             */
            val activityAndHome =
                methods.firstOrNull {

                    val p =
                        it.parameterTypes

                    p.size == 2 &&
                        acceptsActivity(
                            p[0]
                        ) &&
                        acceptsHomeId(
                            p[1]
                        )
                }

            /*
             * Otherwise use Tuya's documented
             * startDeviceActiveAction(Activity) entry point.
             */
            val activityOnly =
                methods.firstOrNull {

                    val p =
                        it.parameterTypes

                    p.size == 1 &&
                        acceptsActivity(
                            p[0]
                        )
                }

            val chosen =
                activityAndHome
                    ?: activityOnly

            if (
                chosen == null
            ) {

                val exposed =
                    methods.joinToString(
                        separator = "\n"
                    ) {

                        it.toGenericString()
                    }

                wifiPairingStatus.text =
                    "● UNSUPPORTED PAIRING METHOD SIGNATURE\n\n" +
                        exposed

                wifiPairingStatus.setTextColor(
                    red
                )

                log(
                    "TUYA WIFI PAIRING: unsupported start methods:\n$exposed"
                )

                return
            }

            wifiPairingStatus.text =
                "● OPENING TUYA PAIRING UI...\n\n" +
                    "Target Home ID: $homeId\n\n" +
                    "IMPORTANT:\n" +
                    "Choose the normal Wi-Fi / EZ / AP setup for the MOES bulb.\n" +
                    "Do NOT use the Matter QR code."

            wifiPairingStatus.setTextColor(
                green
            )

            log(
                "TUYA WIFI PAIRING LAUNCH\n" +
                    "Manager: ${managerClass.name}\n" +
                    "Method: ${chosen.toGenericString()}\n" +
                    "Target Home ID: $homeId"
            )

            if (
                chosen.parameterTypes.size ==
                2
            ) {

                val convertedHomeId =
                    convertHomeId(
                        homeId,
                        chosen.parameterTypes[1]
                    )

                invokeMethod(
                    chosen,
                    manager,
                    activity,
                    convertedHomeId
                )

            } else {

                invokeMethod(
                    chosen,
                    manager,
                    activity
                )
            }

        } catch (
            t: Throwable
        ) {

            val actual =
                rootCause(
                    t
                )

            wifiPairingStatus.text =
                "● TUYA PAIRING LAUNCH FAILED\n\n" +
                    "${actual.javaClass.simpleName}\n" +
                    "${actual.message ?: "No message"}"

            wifiPairingStatus.setTextColor(
                red
            )

            log(
                "TUYA WIFI PAIRING EXCEPTION: " +
                    "${actual.javaClass.name}: " +
                    "${actual.message}"
            )
        }
    }

    // =====================================================
    // ACTIVATOR LISTENER
    // =====================================================

    private fun attachActivatorListener(
        managerClass: Class<*>,
        manager: Any,
        listenerClass: Class<*>
    ) {

        try {

            val addListener =
                managerClass.methods
                    .firstOrNull {

                        it.name ==
                            "addListener" &&
                            it.parameterTypes.size ==
                            1 &&
                            it.parameterTypes[0]
                                .isAssignableFrom(
                                    listenerClass
                                )
                    }
                    ?: managerClass.methods
                        .firstOrNull {

                            it.name ==
                                "addListener" &&
                                it.parameterTypes.size ==
                                1
                        }
                    ?: return

            val proxy =
                Proxy.newProxyInstance(
                    listenerClass.classLoader,
                    arrayOf(
                        listenerClass
                    )
                ) { proxyObject, method, args ->

                    when (
                        method.name
                    ) {

                        "toString" -> {

                            
                                "MatterDiagnosticTuyaActivatorListener"
                        }

                        "hashCode" -> {

                            
                                System.identityHashCode(
                                    proxyObject
                                )
                        }

                        "equals" -> {

                            
                                proxyObject ===
                                    args?.firstOrNull()
                        }

                        "onDevicesAdd" -> {

                            val value =
                                args
                                    ?.firstOrNull()
                                    ?.toString()
                                    ?: "[]"

                            log(
                                "TUYA PAIRING CALLBACK onDevicesAdd: $value"
                            )

                            activity.runOnUiThread {

                                if (
                                    dialog.isShowing
                                ) {

                                    status.text =
                                        "● DEVICE ADDED — REFRESHING HOME"

                                    status.setTextColor(
                                        green
                                    )

                                    wifiPairingStatus.text =
                                        "● TUYA REPORTED DEVICE ADDED\n\n" +
                                            "Device IDs: $value\n\n" +
                                            "Refreshing the diagnostic home..."

                                    wifiPairingStatus.setTextColor(
                                        green
                                    )

                                    mainHandler.postDelayed(
                                        {
                                            if (
                                                dialog.isShowing
                                            ) {

                                                loadHomes()
                                            }
                                        },
                                        1200L
                                    )
                                }
                            }
                        }

                        "onRoomDataUpdate" -> {

                            log(
                                "TUYA PAIRING CALLBACK onRoomDataUpdate"
                            )

                            activity.runOnUiThread {

                                if (
                                    dialog.isShowing
                                ) {

                                    mainHandler.postDelayed(
                                        {
                                            if (
                                                dialog.isShowing
                                            ) {

                                                loadHomes()
                                            }
                                        },
                                        1000L
                                    )
                                }
                            }
                        }

                        "onOpenDevicePanel" -> {

                            val devId =
                                args
                                    ?.firstOrNull()
                                    ?.toString()
                                    ?: "(unknown)"

                            log(
                                "TUYA PAIRING CALLBACK onOpenDevicePanel: $devId"
                            )
                        }

                        "onExitConfigBiz" -> {

                            log(
                                "TUYA PAIRING CALLBACK onExitConfigBiz"
                            )

                            activity.runOnUiThread {

                                if (
                                    dialog.isShowing
                                ) {

                                    wifiPairingStatus.text =
                                        "● TUYA PAIRING UI CLOSED\n\n" +
                                            "Refreshing home data..."

                                    wifiPairingStatus.setTextColor(
                                        orange
                                    )

                                    mainHandler.postDelayed(
                                        {
                                            if (
                                                dialog.isShowing
                                            ) {

                                                loadHomes()
                                            }
                                        },
                                        700L
                                    )
                                }
                            }
                        }

                        else -> {

                            log(
                                "TUYA PAIRING CALLBACK ${method.name}"
                            )
                        }
                    }

                    defaultReturnValue(
                        method.returnType
                    )
                }

            activatorListenerProxy =
                proxy

            invokeMethod(
                addListener,
                manager,
                proxy
            )

            log(
                "TUYA PAIRING LISTENER ATTACHED: ${listenerClass.name}"
            )

        } catch (
            t: Throwable
        ) {

            val actual =
                rootCause(
                    t
                )

            log(
                "TUYA PAIRING LISTENER ERROR: " +
                    "${actual.javaClass.simpleName}: " +
                    "${actual.message}"
            )
        }
    }

    // =====================================================
    // DETACH LISTENER
    // =====================================================

    private fun detachActivatorListener() {

        val managerClass =
            activatorManagerClass
                ?: return

        val manager =
            activatorManagerInstance
                ?: return

        val proxy =
            activatorListenerProxy
                ?: return

        try {

            val removeListener =
                managerClass.methods
                    .firstOrNull {

                        (
                            it.name ==
                                "removeListener" ||
                                it.name ==
                                "removeDeviceActiveListener"
                            ) &&
                            it.parameterTypes.size ==
                            1
                    }

            if (
                removeListener != null
            ) {

                invokeMethod(
                    removeListener,
                    manager,
                    proxy
                )
            }

        } catch (
            ignored: Throwable
        ) {
        }

        activatorListenerProxy =
            null
    }

    // =====================================================
    // SET TARGET HOME
    // =====================================================

    private fun setActivatorHomeIfSupported(
        managerClass: Class<*>,
        manager: Any,
        homeId: Long
    ) {

        val candidateNames =
            listOf(
                "setHomeId",
                "setCurrentHomeId",
                "setRelationId",
                "setCurrentRelationId"
            )

        for (
            name in candidateNames
        ) {

            val method =
                managerClass.methods
                    .firstOrNull {

                        it.name ==
                            name &&
                            it.parameterTypes.size ==
                            1 &&
                            acceptsHomeId(
                                it.parameterTypes[0]
                            )
                    }
                    ?: continue

            try {

                val converted =
                    convertHomeId(
                        homeId,
                        method.parameterTypes[0]
                    )

                invokeMethod(
                    method,
                    manager,
                    converted
                )

                log(
                    "TUYA PAIRING TARGET HOME SET using ${method.name}: $homeId"
                )

                return

            } catch (
                ignored: Throwable
            ) {
            }
        }

        log(
            "TUYA PAIRING: no explicit home setter exposed; " +
                "launcher overload/current BizBundle home will be used."
        )
    }

    // =====================================================
    // CLASS DISCOVERY
    // =====================================================

    private fun findRuntimeClass(
        simpleName: String
    ): Class<*>? {

        /*
         * Quick known-name attempts first.
         */
        val guesses =
            when (
                simpleName
            ) {

                "ThingDeviceActivatorManager" -> {

                    listOf(
                        "com.thingclips.smart.activator.plug.mesosphere.ThingDeviceActivatorManager",
                        "com.thingclips.smart.deviceactivator.ThingDeviceActivatorManager",
                        "com.thingclips.smart.activator.ThingDeviceActivatorManager",
                        "com.thingclips.smart.activator.ui.ThingDeviceActivatorManager",
                        "com.thingclips.smart.bizbundle.device_activator.ThingDeviceActivatorManager"
                    )
                }

                "IThingDeviceActiveListener" -> {

                    listOf(
                        "com.thingclips.smart.activator.plug.mesosphere.api.IThingDeviceActiveListener",
                        "com.thingclips.smart.deviceactivator.IThingDeviceActiveListener",
                        "com.thingclips.smart.activator.IThingDeviceActiveListener",
                        "com.thingclips.smart.activator.ui.IThingDeviceActiveListener",
                        "com.thingclips.smart.bizbundle.device_activator.IThingDeviceActiveListener"
                    )
                }

                else -> {

                    emptyList()
                }
            }

        for (
            name in guesses
        ) {

            try {

                return Class.forName(
                    name
                )

            } catch (
                ignored: Throwable
            ) {
            }
        }

        /*
         * If Tuya moved the package, scan the APK dex entries
         * for the exact simple class name.
         */
        val paths =
            mutableListOf<String>()

        activity.applicationInfo.sourceDir
            ?.let {

                paths.add(
                    it
                )
            }

        activity.applicationInfo.splitSourceDirs
            ?.let {

                paths.addAll(
                    it
                )
            }

        val suffix =
            ".$simpleName"

        for (
            path in paths.distinct()
        ) {

            try {

                val dex =
                    DexFile(
                        path
                    )

                try {

                    val entries =
                        dex.entries()

                    while (
                        entries.hasMoreElements()
                    ) {

                        val className =
                            entries.nextElement()

                        if (
                            className.endsWith(
                                suffix
                            )
                        ) {

                            log(
                                "TUYA RUNTIME CLASS FOUND: $className"
                            )

                            return Class.forName(
                                className
                            )
                        }
                    }

                } finally {

                    try {

                        dex.close()

                    } catch (
                        ignored: Throwable
                    ) {
                    }
                }

            } catch (
                ignored: Throwable
            ) {
            }
        }

        return null
    }

    // =====================================================
    // MANAGER INSTANCE
    // =====================================================

    private fun getManagerInstance(
        managerClass: Class<*>
    ): Any? {

        /*
         * Kotlin object classes expose INSTANCE.
         */
        try {

            val field =
                managerClass.getField(
                    "INSTANCE"
                )

            field.isAccessible =
                true

            return field.get(
                null
            )

        } catch (
            ignored: Throwable
        ) {
        }

        try {

            val field =
                managerClass.getDeclaredField(
                    "INSTANCE"
                )

            field.isAccessible =
                true

            return field.get(
                null
            )

        } catch (
            ignored: Throwable
        ) {
        }

        /*
         * Some Java singleton implementations expose
         * getInstance().
         */
        val getInstance =
            managerClass.methods
                .firstOrNull {

                    it.name ==
                        "getInstance" &&
                        it.parameterTypes.isEmpty() &&
                        Modifier.isStatic(
                            it.modifiers
                        )
                }

        if (
            getInstance != null
        ) {

            return getInstance.invoke(
                null
            )
        }

        return null
    }

    // =====================================================
    // REFLECTION HELPERS
    // =====================================================

    private fun invokeMethod(
        method: Method,
        receiver: Any?,
        vararg args: Any?
    ): Any? {

        method.isAccessible =
            true

        return method.invoke(
            if (
                Modifier.isStatic(
                    method.modifiers
                )
            ) {
                null
            } else {
                receiver
            },
            *args
        )
    }

    private fun acceptsActivity(
        type: Class<*>
    ): Boolean {

        return type.isAssignableFrom(
            activity.javaClass
        ) ||
            Activity::class.java.isAssignableFrom(
                type
            )
    }

    private fun acceptsHomeId(
        type: Class<*>
    ): Boolean {

        return type ==
            java.lang.Long.TYPE ||
            type ==
            java.lang.Long::class.java ||
            type ==
            java.lang.Integer.TYPE ||
            type ==
            java.lang.Integer::class.java ||
            type ==
            String::class.java
    }

    private fun convertHomeId(
        homeId: Long,
        type: Class<*>
    ): Any {

        return when (
            type
        ) {

            java.lang.Integer.TYPE,
            java.lang.Integer::class.java -> {

                homeId.toInt()
            }

            String::class.java -> {

                homeId.toString()
            }

            else -> {

                homeId
            }
        }
    }

    private fun defaultReturnValue(
        type: Class<*>
    ): Any? {

        return when (
            type
        ) {

            java.lang.Boolean.TYPE ->
                false

            java.lang.Byte.TYPE ->
                0.toByte()

            java.lang.Short.TYPE ->
                0.toShort()

            java.lang.Integer.TYPE ->
                0

            java.lang.Long.TYPE ->
                0L

            java.lang.Float.TYPE ->
                0f

            java.lang.Double.TYPE ->
                0.0

            java.lang.Character.TYPE ->
                '\u0000'

            else ->
                null
        }
    }

    private fun rootCause(
        throwable: Throwable
    ): Throwable {

        var current =
            throwable

        while (
            current.cause != null &&
            current.cause !== current
        ) {

            current =
                current.cause!!
        }

        return current
    }

    // =====================================================
    // MATTER SHARE TEST
    // =====================================================

    private fun runMatterShareTest() {

        val device =
            selectedDevice
                ?: return

        testShareButton.isEnabled =
            false

        testShareButton.alpha =
            0.45f

        shareStatus.text =
            "Testing Matter communication pipeline..."

        shareStatus.setTextColor(
            orange
        )

        try {

            val fabricDevice:
                IThingMatterMultipleFabricDevice =
                ThingHomeSdk
                    .newMatterMultipleFabricDeviceInstance(
                        device.devId
                    )

            val pipelineAvailable =
                fabricDevice
                    .checkPipelineAvailable()

            val started =
                System.currentTimeMillis()

            shareStatus.text =
                buildString {

                    append(
                        "Device: ${device.name}\n"
                    )

                    append(
                        "Device Matter flag: ${safeMatter(device)}\n"
                    )

                    append(
                        "Pipeline available: $pipelineAvailable\n\n"
                    )

                    append(
                        "Requesting a fresh Matter sharing window..."
                    )
                }

            log(
                "TUYA MATTER SHARE START\n" +
                    "Device=${device.name}\n" +
                    "devId=${device.devId}\n" +
                    "isMatter=${safeMatter(device)}\n" +
                    "pipeline=$pipelineAvailable"
            )

            fabricDevice
                .sendEnhancedCommissioningCommand(
                    true,
                    object :
                        IThingMultipleFabricCallback {

                        override fun onNetworkInfo(
                            ssid: String?
                        ) {

                            activity.runOnUiThread {

                                shareStatus.text =
                                    shareStatus.text.toString() +
                                        "\nNetwork info: " +
                                        "${ssid ?: "(not returned)"}"
                            }

                            log(
                                "TUYA MATTER NETWORK INFO: " +
                                    "${ssid ?: "(none)"}"
                            )
                        }

                        override fun onSuccess(
                            setupCodePayload:
                                IThingMatterMultipleFabricDevice
                                    .SetupCodePayload?
                        ) {

                            activity.runOnUiThread {

                                testShareButton.isEnabled =
                                    true

                                testShareButton.alpha =
                                    1f

                                val elapsed =
                                    System.currentTimeMillis() -
                                        started

                                if (
                                    setupCodePayload ==
                                    null
                                ) {

                                    shareStatus.text =
                                        "● MATTER SHARE RETURNED NULL\n\n" +
                                            "Pipeline available: " +
                                            "$pipelineAvailable"

                                    shareStatus.setTextColor(
                                        red
                                    )

                                    log(
                                        "TUYA MATTER SHARE: callback success but payload was null."
                                    )

                                    return@runOnUiThread
                                }

                                shareStatus.text =
                                    buildString {

                                        append(
                                            "● MATTER SHARE SUCCESS\n\n"
                                        )

                                        append(
                                            "Device: ${device.name}\n"
                                        )

                                        append(
                                            "Device Matter flag: ${safeMatter(device)}\n"
                                        )

                                        append(
                                            "Pipeline available: $pipelineAvailable\n"
                                        )

                                        append(
                                            "Response time: ${elapsed} ms\n"
                                        )

                                        append(
                                            "Window duration: " +
                                                "${setupCodePayload.duration} sec\n\n"
                                        )

                                        append(
                                            "Setup code:\n"
                                        )

                                        append(
                                            setupCodePayload.setupCode
                                                ?: "(not returned)"
                                        )

                                        append(
                                            "\n\nMatter QR payload:\n"
                                        )

                                        append(
                                            setupCodePayload.qrCodeContent
                                                ?: "(not returned)"
                                        )
                                    }

                                shareStatus.setTextColor(
                                    green
                                )

                                log(
                                    "TUYA MATTER SHARE SUCCESS\n" +
                                        "Device=${device.name}\n" +
                                        "MatterFlag=${safeMatter(device)}\n" +
                                        "pipeline=$pipelineAvailable\n" +
                                        "response=${elapsed}ms\n" +
                                        "duration=${setupCodePayload.duration}s"
                                )
                            }
                        }

                        override fun onError(
                            errorCode: String?,
                            errorMessage: String?
                        ) {

                            activity.runOnUiThread {

                                testShareButton.isEnabled =
                                    true

                                testShareButton.alpha =
                                    1f

                                val elapsed =
                                    System.currentTimeMillis() -
                                        started

                                val meaning =
                                    explainMatterError(
                                        errorCode
                                    )

                                shareStatus.text =
                                    buildString {

                                        append(
                                            "● MATTER SHARE FAILED\n\n"
                                        )

                                        append(
                                            "Device: ${device.name}\n"
                                        )

                                        append(
                                            "Device Matter flag: ${safeMatter(device)}\n"
                                        )

                                        append(
                                            "Pipeline available: $pipelineAvailable\n"
                                        )

                                        append(
                                            "Response time: ${elapsed} ms\n"
                                        )

                                        append(
                                            "Error code: " +
                                                "${errorCode ?: "(none)"}\n"
                                        )

                                        append(
                                            "Message: " +
                                                "${errorMessage ?: "(none)"}"
                                        )

                                        if (
                                            meaning.isNotBlank()
                                        ) {

                                            append(
                                                "\n\nMeaning:\n$meaning"
                                            )
                                        }
                                    }

                                shareStatus.setTextColor(
                                    red
                                )

                                log(
                                    "TUYA MATTER SHARE FAILED\n" +
                                        "Device=${device.name}\n" +
                                        "MatterFlag=${safeMatter(device)}\n" +
                                        "pipeline=$pipelineAvailable\n" +
                                        "code=${errorCode ?: "(none)"}\n" +
                                        "message=${errorMessage ?: "(none)"}"
                                )
                            }
                        }
                    }
                )

        } catch (
            t: Throwable
        ) {

            testShareButton.isEnabled =
                true

            testShareButton.alpha =
                1f

            val actual =
                rootCause(
                    t
                )

            shareStatus.text =
                "● MATTER TEST EXCEPTION\n\n" +
                    "Device: ${device.name}\n" +
                    "Matter flag: ${safeMatter(device)}\n\n" +
                    "${actual.javaClass.simpleName}\n" +
                    "${actual.message ?: "No message"}"

            shareStatus.setTextColor(
                red
            )

            log(
                "TUYA MATTER TEST EXCEPTION\n" +
                    "Device=${device.name}\n" +
                    "MatterFlag=${safeMatter(device)}\n" +
                    "${actual.javaClass.name}: " +
                    "${actual.message}"
            )
        }
    }

    // =====================================================
    // TUYA MATTER ERROR MEANINGS
    // =====================================================

    private fun explainMatterError(
        code: String?
    ): String {

        return when (
            code
        ) {

            "3020" ->
                "Failed to sign or issue the Matter NOC chain."

            "3027" ->
                "The Matter device is offline on all available communication channels."

            "3037" ->
                "Tuya failed while reading Matter device properties."

            "3051" ->
                "The device failed to open its Matter sharing / pairing window."

            "3055" ->
                "Failed to remove a Matter fabric."

            "3057" ->
                "Tuya's API request failed while processing the Matter fabric operation."

            "3058" ->
                "Failed to close the existing Matter pairing window."

            "3059" ->
                "The device has no available Matter fabric slots."

            else ->
                ""
        }
    }

    // =====================================================
    // DUPLICATE HOME
    // =====================================================

    private fun duplicateCandidate():
        HomeState? {

        val current =
            cachedHomeId

        val candidates =
            homes.filter {

                it.summary.name.equals(
                    "Matter Diagnostic",
                    ignoreCase = true
                ) &&
                    it.summary.homeId !=
                    current
            }

        return if (
            candidates.size ==
            1
        ) {

            candidates.first()

        } else {

            null
        }
    }

    // =====================================================
    // DUPLICATE BUTTON
    // =====================================================

    private fun updateDuplicateDeleteButton() {

        val duplicate =
            duplicateCandidate()

        if (
            duplicate == null
        ) {

            deleteDuplicateButton.text =
                "NO SINGLE DUPLICATE HOME FOUND"

            deleteDuplicateButton.setTextColor(
                muted
            )

            deleteDuplicateButton.setBackgroundColor(
                card2
            )

            deleteDuplicateButton.isEnabled =
                false

            deleteDuplicateButton.alpha =
                0.45f

            return
        }

        val id =
            duplicate.summary.homeId

        if (
            !duplicate.detailLoaded
        ) {

            deleteDuplicateButton.text =
                "DUPLICATE $id — CONTENTS NOT VERIFIED"

            deleteDuplicateButton.isEnabled =
                false

            deleteDuplicateButton.alpha =
                0.45f

            return
        }

        val bean =
            duplicate.detail
                ?: run {

                    deleteDuplicateButton.text =
                        "DUPLICATE $id — CONTENTS NOT VERIFIED"

                    deleteDuplicateButton.isEnabled =
                        false

                    deleteDuplicateButton.alpha =
                        0.45f

                    return
                }

        val safe =
            isHomeSafeToDelete(
                bean
            )

        if (
            safe
        ) {

            deleteDuplicateButton.text =
                "DELETE EMPTY DUPLICATE HOME $id"

            deleteDuplicateButton.setTextColor(
                white
            )

            deleteDuplicateButton.setBackgroundColor(
                red
            )

            deleteDuplicateButton.isEnabled =
                true

            deleteDuplicateButton.alpha =
                1f

        } else {

            deleteDuplicateButton.text =
                "DUPLICATE $id CONTAINS DATA — DELETE BLOCKED"

            deleteDuplicateButton.setTextColor(
                muted
            )

            deleteDuplicateButton.setBackgroundColor(
                card2
            )

            deleteDuplicateButton.isEnabled =
                false

            deleteDuplicateButton.alpha =
                0.6f
        }
    }

    // =====================================================
    // SAFE HOME DELETE CHECK
    // =====================================================

    private fun isHomeSafeToDelete(
        bean: HomeBean
    ): Boolean {

        return bean.deviceList
            .orEmpty()
            .isEmpty() &&
            bean.sharedDeviceList
                .orEmpty()
                .isEmpty() &&
            bean.groupList
                .orEmpty()
                .isEmpty() &&
            bean.sharedGroupList
                .orEmpty()
                .isEmpty() &&
            bean.meshList
                .orEmpty()
                .isEmpty() &&
            bean.sigMeshList
                .orEmpty()
                .isEmpty()
    }

    // =====================================================
    // CONFIRM DELETE
    // =====================================================

    private fun confirmDeleteDuplicate() {

        val duplicate =
            duplicateCandidate()
                ?: return

        val bean =
            duplicate.detail
                ?: return

        if (
            !duplicate.detailLoaded ||
            !isHomeSafeToDelete(
                bean
            )
        ) {

            updateDuplicateDeleteButton()

            return
        }

        AlertDialog
            .Builder(
                activity
            )
            .setTitle(
                "Delete duplicate Tuya home?"
            )
            .setMessage(
                "Home: ${bean.name}\n" +
                    "Home ID: ${bean.homeId}\n\n" +
                    "The app verified that this home contains no devices, " +
                    "shared devices, groups or mesh networks.\n\n" +
                    "Current diagnostic home $cachedHomeId will not be deleted."
            )
            .setNegativeButton(
                "Cancel",
                null
            )
            .setPositiveButton(
                "Delete empty home"
            ) { _, _ ->

                deleteDuplicateHome(
                    bean.homeId
                )
            }
            .show()
    }

    // =====================================================
    // DELETE DUPLICATE
    // =====================================================

    private fun deleteDuplicateHome(
        homeId: Long
    ) {

        if (
            homeId ==
            cachedHomeId
        ) {

            status.text =
                "● DELETE BLOCKED — CURRENT HOME"

            status.setTextColor(
                red
            )

            return
        }

        val candidate =
            homes.firstOrNull {

                it.summary.homeId ==
                    homeId
            }

        val bean =
            candidate?.detail

        if (
            candidate == null ||
            !candidate.detailLoaded ||
            bean == null ||
            !isHomeSafeToDelete(
                bean
            )
        ) {

            status.text =
                "● DELETE BLOCKED — HOME NOT VERIFIED EMPTY"

            status.setTextColor(
                red
            )

            return
        }

        deleteDuplicateButton.isEnabled =
            false

        deleteDuplicateButton.alpha =
            0.45f

        deleteDuplicateButton.text =
            "DELETING HOME $homeId..."

        ThingHomeSdk
            .newHomeInstance(
                homeId
            )
            .dismissHome(
                object :
                    IResultCallback {

                    override fun onSuccess() {

                        activity.runOnUiThread {

                            status.text =
                                "● DUPLICATE HOME DELETED"

                            status.setTextColor(
                                green
                            )

                            log(
                                "TUYA DUPLICATE HOME DELETED: $homeId"
                            )

                            loadHomes()
                        }
                    }

                    override fun onError(
                        code: String?,
                        error: String?
                    ) {

                        activity.runOnUiThread {

                            status.text =
                                "● HOME DELETE FAILED"

                            status.setTextColor(
                                red
                            )

                            deleteDuplicateButton.text =
                                "DELETE FAILED — RETRY AFTER REFRESH"

                            log(
                                "TUYA HOME DELETE ERROR: " +
                                    "home=$homeId " +
                                    "code=${code ?: "(none)"} " +
                                    "message=${error ?: "(none)"}"
                            )
                        }
                    }
                }
            )
    }

    // =====================================================
    // HOME INVENTORY LOG
    // =====================================================

    private fun logHomeInventory() {

        val report =
            StringBuilder()

        report.append(
            "TUYA HOME INVENTORY\n"
        )

        for (
            state in homes
        ) {

            report.append(
                "Home ${state.summary.homeId} " +
                    "\"${state.summary.name}\""
            )

            if (
                state.summary.homeId ==
                cachedHomeId
            ) {

                report.append(
                    " [CURRENT]"
                )
            }

            if (
                state.detailLoaded
            ) {

                val bean =
                    state.detail!!

                val devices =
                    bean.deviceList.orEmpty()

                report.append(
                    ": devices=${devices.size}, " +
                        "sharedDevices=${bean.sharedDeviceList.orEmpty().size}, " +
                        "groups=${bean.groupList.orEmpty().size}, " +
                        "matter=${devices.count { safeMatter(it) }}"
                )

            } else {

                report.append(
                    ": DETAIL ERROR ${state.detailError}"
                )
            }

            report.append(
                "\n"
            )
        }

        log(
            report.toString()
        )
    }

    // =====================================================
    // DEVICE HELPERS
    // =====================================================

    private fun safeMatter(
        device: DeviceBean
    ): Boolean {

        return try {

            device.isMatter

        } catch (
            t: Throwable
        ) {

            false
        }
    }

    private fun safeOnline(
        device: DeviceBean
    ): Boolean {

        return try {

            device.getIsOnline()

        } catch (
            t: Throwable
        ) {

            try {

                device.isCloudOnline

            } catch (
                ignored: Throwable
            ) {

                false
            }
        }
    }

    // =====================================================
    // LOG
    // =====================================================

    private fun log(
        message: String
    ) {

        AppLog.add(
            activity,
            message
        )
    }

    // =====================================================
    // UI
    // =====================================================

    private fun sectionTitle(
        text: String
    ): TextView {

        return TextView(
            activity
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

            setPadding(
                0,
                dp(6),
                0,
                dp(7)
            )
        }
    }

    private fun statusText(
        text: String,
        colour: Int
    ): TextView {

        return TextView(
            activity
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
                0,
                0,
                dp(14)
            )
        }
    }

    private fun bodyText(
        text: String
    ): TextView {

        return TextView(
            activity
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

    private fun darkSpinnerAdapter(
        items: List<String>
    ): ArrayAdapter<String> {

        return object :
            ArrayAdapter<String>(
                activity,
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

                view.textSize =
                    14f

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

                view.textSize =
                    13f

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

    private fun roundedBackground(
        colour: Int,
        radius: Int
    ): GradientDrawable {

        return GradientDrawable().apply {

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
            View(
                activity
            ).apply {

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
                activity.resources
                    .displayMetrics
                    .density
            ).toInt()
    }
}