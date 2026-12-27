package com.nick.matterdiag

import android.app.Application
import android.util.Log

import com.thingclips.smart.api.router.UrlBuilder
import com.thingclips.smart.api.service.RouteEventListener
import com.thingclips.smart.api.service.ServiceEventListener
import com.thingclips.smart.commonbiz.bizbundle.family.api.AbsBizBundleFamilyService
import com.thingclips.smart.home.sdk.ThingHomeSdk
import com.thingclips.smart.optimus.sdk.ThingOptimusSdk
import com.thingclips.smart.wrapper.api.ThingWrapper

import java.lang.reflect.Modifier

class MatterDiagnosticApp :
    Application() {

    companion object {

        private const val TAG =
            "MatterDiagnosticApp"

        private const val FALLBACK_HOME_ID =
            154783035L

        private const val HOME_NAME =
            "Matter Diagnostic"
    }

    private lateinit var familyService:
        BizBundleFamilyServiceImpl

    override fun onCreate() {

        super.onCreate()

        record(
            "Application.onCreate started"
        )

        // =================================================
        // FRESCO
        // =================================================

        initialiseFresco()

        // =================================================
        // TUYA CORE SDK
        // =================================================

        try {

            ThingHomeSdk.setDebugMode(
                true
            )

            ThingHomeSdk.init(
                this
            )

            record(
                "ThingHomeSdk initialised"
            )

        } catch (
            t: Throwable
        ) {

            recordError(
                "ThingHomeSdk init failed",
                t
            )
        }

        // =================================================
        // TUYA UI BIZBUNDLE FRAMEWORK
        // =================================================

        try {

            ThingWrapper.init(
                this,

                object :
                    RouteEventListener {

                    override fun onFaild(
                        errorCode: Int,
                        urlBuilder: UrlBuilder
                    ) {

                        record(
                            "RouteEventListener.onFaild(" +
                                "$errorCode, " +
                                "target=${urlBuilder.target}, " +
                                "params=${urlBuilder.params}" +
                                ")"
                        )
                    }
                },

                object :
                    ServiceEventListener {

                    override fun onFaild(
                        serviceName: String
                    ) {

                        record(
                            "ServiceEventListener.onFaild(" +
                                serviceName +
                                ")"
                        )
                    }
                }
            )

            record(
                "THING WRAPPER INIT SUCCESS"
            )

        } catch (
            t: Throwable
        ) {

            recordError(
                "ThingWrapper init failed",
                t
            )
        }

        // =================================================
        // TUYA THEME
        // =================================================

        initialiseTheme()

        // =================================================
        // TUYA OPTIMUS
        // =================================================

        try {

            ThingOptimusSdk.init(
                this
            )

            record(
                "ThingOptimusSdk initialised"
            )

        } catch (
            t: Throwable
        ) {

            recordError(
                "ThingOptimusSdk init failed",
                t
            )
        }

        // =================================================
        // REGISTER TUYA HOME / FAMILY SERVICE
        // =================================================

        initialiseFamilyService()

        // =================================================
        // NOTIFY BIZBUNDLE OF EXISTING LOGIN
        // =================================================

        try {

            val loggedIn =
                ThingHomeSdk
                    .getUserInstance()
                    .isLogin

            record(
                "Tuya account logged in: $loggedIn"
            )

            if (
                loggedIn
            ) {

                ThingWrapper.onLogin()

                record(
                    "THING WRAPPER LOGIN NOTIFIED"
                )
            }

        } catch (
            t: Throwable
        ) {

            recordError(
                "ThingWrapper login notification failed",
                t
            )
        }

        record(
            "Application initialisation complete"
        )
    }

    // =====================================================
    // FAMILY SERVICE
    // =====================================================

    private fun initialiseFamilyService() {

        try {

            val preferences =
                getSharedPreferences(
                    "matter_diag",
                    MODE_PRIVATE
                )

            val storedHomeId =
                preferences.getLong(
                    "home_id",
                    FALLBACK_HOME_ID
                )

            val homeId =
                if (
                    storedHomeId >
                    0L
                ) {

                    storedHomeId

                } else {

                    FALLBACK_HOME_ID
                }

            familyService =
                BizBundleFamilyServiceImpl()

            /*
             * Tuya documentation requires the host app to
             * register this service before using UI BizBundles.
             */
            ThingWrapper.registerService(
                AbsBizBundleFamilyService::class.java,
                familyService
            )

            record(
                "FAMILY SERVICE REGISTERED"
            )

            /*
             * This is the critical call.
             *
             * It sets Tuya's current home/relation context.
             */
            familyService.shiftCurrentFamily(
                homeId,
                HOME_NAME
            )

            record(
                "CURRENT TUYA FAMILY SET"
            )

            record(
                "Current Home ID: $homeId"
            )

            record(
                "Current Home Name: $HOME_NAME"
            )

            record(
                "Family service reports Home ID: " +
                    familyService.currentHomeId
            )

        } catch (
            t: Throwable
        ) {

            recordError(
                "Family service setup failed",
                t
            )
        }
    }

    // =====================================================
    // FRESCO
    // =====================================================

    private fun initialiseFresco() {

        try {

            val frescoClass =
                Class.forName(
                    "com.facebook.drawee.backends.pipeline.Fresco"
                )

            val method =
                frescoClass.methods
                    .firstOrNull {

                        it.name ==
                            "initialize" &&
                            it.parameterTypes.size ==
                            1 &&
                            it.parameterTypes[0]
                                .isInstance(
                                    this
                                )
                    }

            if (
                method !=
                null
            ) {

                method.invoke(
                    null,
                    this
                )

                record(
                    "Fresco initialised"
                )

            } else {

                record(
                    "Fresco initialize(Context) not found"
                )
            }

        } catch (
            e: ClassNotFoundException
        ) {

            record(
                "Fresco not present - skipped"
            )

        } catch (
            t: Throwable
        ) {

            recordError(
                "Fresco init failed",
                t
            )
        }
    }

    // =====================================================
    // THEME
    // =====================================================

    private fun initialiseTheme() {

        try {

            val themeClass =
                Class.forName(
                    "com.thingclips.smart.theme.ThingThemeInitializer"
                )

            val instance =
                findSingletonInstance(
                    themeClass
                )

            val method =
                (
                    themeClass.methods.toList() +
                        themeClass.declaredMethods.toList()
                    )
                    .distinctBy {

                        it.toGenericString()
                    }
                    .firstOrNull {

                        it.name ==
                            "init" &&
                            it.parameterTypes.size ==
                            1 &&
                            it.parameterTypes[0]
                                .isInstance(
                                    this
                                )
                    }

            if (
                method ==
                null
            ) {

                record(
                    "Theme initializer method not found"
                )

                return
            }

            method.isAccessible =
                true

            val receiver =
                if (
                    Modifier.isStatic(
                        method.modifiers
                    )
                ) {

                    null

                } else {

                    instance
                }

            method.invoke(
                receiver,
                this
            )

            record(
                "THING THEME INIT SUCCESS"
            )

        } catch (
            t: Throwable
        ) {

            recordError(
                "ThingThemeInitializer init failed",
                t
            )
        }
    }

    // =====================================================
    // SINGLETON HELPER
    // =====================================================

    private fun findSingletonInstance(
        targetClass: Class<*>
    ): Any? {

        try {

            val field =
                targetClass.getField(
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
                targetClass.getDeclaredField(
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

            val method =
                targetClass.methods
                    .firstOrNull {

                        it.name ==
                            "getInstance" &&
                            it.parameterTypes.isEmpty() &&
                            Modifier.isStatic(
                                it.modifiers
                            )
                    }

            if (
                method !=
                null
            ) {

                return method.invoke(
                    null
                )
            }

        } catch (
            ignored: Throwable
        ) {
        }

        return null
    }

    // =====================================================
    // ROOT CAUSE
    // =====================================================

    private fun rootCause(
        throwable: Throwable
    ): Throwable {

        var current =
            throwable

        while (
            current.cause !=
            null &&
            current.cause !==
            current
        ) {

            current =
                current.cause!!
        }

        return current
    }

    // =====================================================
    // LOGGING
    // =====================================================

    private fun record(
        message: String
    ) {

        Log.d(
            TAG,
            message
        )

        try {

            AppLog.add(
                this,
                "TUYA APP INIT: $message"
            )

        } catch (
            ignored: Throwable
        ) {
        }
    }

    private fun recordError(
        label: String,
        throwable: Throwable
    ) {

        val actual =
            rootCause(
                throwable
            )

        val message =
            "$label — " +
                "${actual.javaClass.name}: " +
                "${actual.message ?: "No message"}"

        Log.e(
            TAG,
            message,
            actual
        )

        try {

            AppLog.add(
                this,
                "TUYA APP INIT ERROR: $message"
            )

        } catch (
            ignored: Throwable
        ) {
        }
    }
}