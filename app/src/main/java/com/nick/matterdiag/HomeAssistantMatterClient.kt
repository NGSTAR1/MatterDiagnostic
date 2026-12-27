package com.nick.matterdiag

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigInteger
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class HomeAssistantMatterClient(
    private val localUrl: String,
    private val remoteUrl: String
) {

    data class EntityInfo(
        val entityId: String,
        val name: String,
        val state: String,
        val platform: String?
    )

    data class MatterDeviceInfo(
        val deviceId: String,
        val name: String,
        val manufacturer: String?,
        val model: String?,
        val nodeId: String?,
        val nodeIdHex: String?,
        val entities: List<EntityInfo>,
        val availability: String
    )

    data class Result(
        val success: Boolean,
        val route: String,
        val devices: List<MatterDeviceInfo>,
        val matterConfigEntries: Int,
        val error: String?
    )

    private val client =
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .build()

    fun discover(
        token: String
    ): Result {

        val local =
            discoverOne(
                baseUrl = localUrl,
                route = "LOCAL",
                token = token
            )

        if (local.success) {
            return local
        }

        val remote =
            discoverOne(
                baseUrl = remoteUrl,
                route = "NABU CASA",
                token = token
            )

        if (remote.success) {
            return remote
        }

        return Result(
            success = false,
            route = "NONE",
            devices = emptyList(),
            matterConfigEntries = 0,
            error =
                "Local: ${local.error}\n" +
                    "Nabu Casa: ${remote.error}"
        )
    }

    private fun discoverOne(
        baseUrl: String,
        route: String,
        token: String
    ): Result {

        val latch =
            CountDownLatch(1)

        val finalResult =
            AtomicReference<Result>()

        val matterEntryIds =
            mutableSetOf<String>()

        var devicesJson =
            JSONArray()

        var entitiesJson =
            JSONArray()

        var statesJson =
            JSONArray()

        val request =
            Request.Builder()
                .url(
                    websocketUrl(
                        baseUrl
                    )
                )
                .build()

        val listener =
            object : WebSocketListener() {

                override fun onMessage(
                    webSocket: WebSocket,
                    text: String
                ) {

                    try {

                        val json =
                            JSONObject(text)

                        when (
                            json.optString("type")
                        ) {

                            "auth_required" -> {

                                webSocket.send(
                                    JSONObject()
                                        .put(
                                            "type",
                                            "auth"
                                        )
                                        .put(
                                            "access_token",
                                            token
                                        )
                                        .toString()
                                )
                            }

                            "auth_ok" -> {

                                webSocket.send(
                                    JSONObject()
                                        .put(
                                            "id",
                                            1
                                        )
                                        .put(
                                            "type",
                                            "config_entries/get"
                                        )
                                        .put(
                                            "domain",
                                            "matter"
                                        )
                                        .toString()
                                )
                            }

                            "auth_invalid" -> {

                                finalResult.set(
                                    Result(
                                        success = false,
                                        route = route,
                                        devices = emptyList(),
                                        matterConfigEntries = 0,
                                        error =
                                            "Home Assistant WebSocket authentication failed."
                                    )
                                )

                                latch.countDown()
                                webSocket.close(
                                    1000,
                                    "Authentication failed"
                                )
                            }

                            "result" -> {

                                if (
                                    !json.optBoolean(
                                        "success",
                                        false
                                    )
                                ) {

                                    val error =
                                        json.optJSONObject(
                                            "error"
                                        )

                                    finalResult.set(
                                        Result(
                                            success = false,
                                            route = route,
                                            devices = emptyList(),
                                            matterConfigEntries =
                                                matterEntryIds.size,
                                            error =
                                                error?.optString(
                                                    "message"
                                                )
                                                    ?: "HA WebSocket command failed."
                                        )
                                    )

                                    latch.countDown()
                                    webSocket.close(
                                        1000,
                                        "Command failed"
                                    )

                                    return
                                }

                                when (
                                    json.optInt("id")
                                ) {

                                    1 -> {

                                        val entries =
                                            json.optJSONArray(
                                                "result"
                                            ) ?: JSONArray()

                                        for (
                                            i in 0 until entries.length()
                                        ) {

                                            val entry =
                                                entries.optJSONObject(i)
                                                    ?: continue

                                            val id =
                                                entry.optString(
                                                    "entry_id"
                                                ).ifBlank {
                                                    entry.optString(
                                                        "id"
                                                    )
                                                }

                                            if (
                                                id.isNotBlank()
                                            ) {
                                                matterEntryIds.add(
                                                    id
                                                )
                                            }
                                        }

                                        webSocket.send(
                                            JSONObject()
                                                .put(
                                                    "id",
                                                    2
                                                )
                                                .put(
                                                    "type",
                                                    "config/device_registry/list"
                                                )
                                                .toString()
                                        )
                                    }

                                    2 -> {

                                        devicesJson =
                                            json.optJSONArray(
                                                "result"
                                            ) ?: JSONArray()

                                        webSocket.send(
                                            JSONObject()
                                                .put(
                                                    "id",
                                                    3
                                                )
                                                .put(
                                                    "type",
                                                    "config/entity_registry/list"
                                                )
                                                .toString()
                                        )
                                    }

                                    3 -> {

                                        entitiesJson =
                                            json.optJSONArray(
                                                "result"
                                            ) ?: JSONArray()

                                        webSocket.send(
                                            JSONObject()
                                                .put(
                                                    "id",
                                                    4
                                                )
                                                .put(
                                                    "type",
                                                    "get_states"
                                                )
                                                .toString()
                                        )
                                    }

                                    4 -> {

                                        statesJson =
                                            json.optJSONArray(
                                                "result"
                                            ) ?: JSONArray()

                                        val result =
                                            buildInventory(
                                                route = route,
                                                matterEntryIds =
                                                    matterEntryIds,
                                                devicesJson =
                                                    devicesJson,
                                                entitiesJson =
                                                    entitiesJson,
                                                statesJson =
                                                    statesJson
                                            )

                                        finalResult.set(
                                            result
                                        )

                                        latch.countDown()

                                        webSocket.close(
                                            1000,
                                            "Done"
                                        )
                                    }
                                }
                            }
                        }

                    } catch (
                        t: Throwable
                    ) {

                        finalResult.set(
                            Result(
                                success = false,
                                route = route,
                                devices = emptyList(),
                                matterConfigEntries =
                                    matterEntryIds.size,
                                error =
                                    "${t.javaClass.simpleName}: ${t.message}"
                            )
                        )

                        latch.countDown()

                        webSocket.close(
                            1011,
                            "Parse failure"
                        )
                    }
                }

                override fun onFailure(
                    webSocket: WebSocket,
                    t: Throwable,
                    response: Response?
                ) {

                    if (
                        finalResult.get() == null
                    ) {

                        finalResult.set(
                            Result(
                                success = false,
                                route = route,
                                devices = emptyList(),
                                matterConfigEntries = 0,
                                error =
                                    "${t.javaClass.simpleName}: " +
                                        "${t.message ?: "WebSocket failure"}"
                            )
                        )
                    }

                    latch.countDown()
                }
            }

        val socket =
            client.newWebSocket(
                request,
                listener
            )

        val finished =
            latch.await(
                15,
                TimeUnit.SECONDS
            )

        if (!finished) {

            socket.cancel()

            return Result(
                success = false,
                route = route,
                devices = emptyList(),
                matterConfigEntries = 0,
                error = "Timed out waiting for Home Assistant WebSocket."
            )
        }

        return finalResult.get()
            ?: Result(
                success = false,
                route = route,
                devices = emptyList(),
                matterConfigEntries = 0,
                error = "No WebSocket result returned."
            )
    }

    private fun buildInventory(
        route: String,
        matterEntryIds: Set<String>,
        devicesJson: JSONArray,
        entitiesJson: JSONArray,
        statesJson: JSONArray
    ): Result {

        val stateMap =
            mutableMapOf<String, JSONObject>()

        for (
            i in 0 until statesJson.length()
        ) {

            val state =
                statesJson.optJSONObject(i)
                    ?: continue

            val entityId =
                state.optString(
                    "entity_id"
                )

            if (
                entityId.isNotBlank()
            ) {

                stateMap[entityId] =
                    state
            }
        }

        val entitiesByDevice =
            mutableMapOf<String, MutableList<EntityInfo>>()

        for (
            i in 0 until entitiesJson.length()
        ) {

            val entity =
                entitiesJson.optJSONObject(i)
                    ?: continue

            val deviceId =
                entity.optString(
                    "device_id"
                )

            if (
                deviceId.isBlank()
            ) {
                continue
            }

            val entityId =
                entity.optString(
                    "entity_id"
                )

            if (
                entityId.isBlank()
            ) {
                continue
            }

            if (!entity.isNull("disabled_by")) continue

            val stateObject =
                stateMap[entityId]

            val state =
                stateObject?.optString(
                    "state"
                ) ?: "unknown"

            val attributes =
                stateObject?.optJSONObject(
                    "attributes"
                )

            val friendlyName =
                attributes?.optString(
                    "friendly_name"
                )
                    ?.takeIf {
                        it.isNotBlank()
                    }
                    ?: entity.optString(
                        "name"
                    ).takeIf {
                        it.isNotBlank()
                    }
                    ?: entity.optString(
                        "original_name"
                    ).takeIf {
                        it.isNotBlank()
                    }
                    ?: entityId

            val info =
                EntityInfo(
                    entityId = entityId,
                    name = friendlyName,
                    state = state,
                    platform =
                        entity.optString(
                            "platform"
                        ).takeIf {
                            it.isNotBlank()
                        }
                )

            entitiesByDevice
                .getOrPut(
                    deviceId
                ) {
                    mutableListOf()
                }
                .add(
                    info
                )
        }

        val matterDevices =
            mutableListOf<MatterDeviceInfo>()

        for (
            i in 0 until devicesJson.length()
        ) {

            val device =
                devicesJson.optJSONObject(i)
                    ?: continue

            if (
                !belongsToMatter(
                    device,
                    matterEntryIds
                )
            ) {
                continue
            }

            val deviceId =
                device.optString(
                    "id"
                )

            if (
                deviceId.isBlank()
            ) {
                continue
            }

            val name =
                device.optString(
                    "name_by_user"
                ).takeIf {
                    it.isNotBlank()
                }
                    ?: device.optString(
                        "name"
                    ).takeIf {
                        it.isNotBlank()
                    }
                    ?: device.optString(
                        "model"
                    ).takeIf {
                        it.isNotBlank()
                    }
                    ?: "Matter device"

            val manufacturer =
                device.optString(
                    "manufacturer"
                ).takeIf {
                    it.isNotBlank()
                }

            val model =
                device.optString(
                    "model"
                ).takeIf {
                    it.isNotBlank()
                }

            val identifiers =
                device.optJSONArray(
                    "identifiers"
                ) ?: JSONArray()

            val node =
                extractNodeId(
                    identifiers
                )

            val deviceEntities =
                entitiesByDevice[deviceId]
                    .orEmpty()
                    .sortedBy {
                        it.entityId
                    }

            // Only active Matter entities are evidence of Matter availability.
            val matterEntities = deviceEntities.filter { it.platform == "matter" }
            val availability = when {
                matterEntities.isEmpty() -> "UNKNOWN"
                matterEntities.all { it.state == "unavailable" } -> "OFFLINE"
                matterEntities.all { it.state == "unknown" || it.state == "unavailable" } -> "UNKNOWN"
                matterEntities.any { it.state == "unknown" || it.state == "unavailable" } -> "PARTIAL"
                else -> "ONLINE"
            }

            matterDevices.add(
                MatterDeviceInfo(
                    deviceId = deviceId,
                    name = name,
                    manufacturer = manufacturer,
                    model = model,
                    nodeId =
                        node?.first,
                    nodeIdHex =
                        node?.second,
                    entities =
                        deviceEntities,
                    availability =
                        availability
                )
            )
        }

        return Result(
            success = true,
            route = route,
            devices =
                matterDevices.sortedWith(
                    compareBy<MatterDeviceInfo> {
                        it.name.lowercase()
                    }.thenBy {
                        it.nodeId ?: ""
                    }
                ),
            matterConfigEntries =
                matterEntryIds.size,
            error = null
        )
    }

    private fun belongsToMatter(
        device: JSONObject,
        matterEntryIds: Set<String>
    ): Boolean {

        val primary =
            device.optString(
                "config_entry_id"
            )

        if (
            primary.isNotBlank() &&
            primary in matterEntryIds
        ) {
            return true
        }

        val oldEntries =
            device.optJSONArray(
                "config_entries"
            )

        if (
            oldEntries != null
        ) {

            for (
                i in 0 until oldEntries.length()
            ) {

                if (
                    oldEntries.optString(i)
                        in matterEntryIds
                ) {
                    return true
                }
            }
        }

        return false
    }

    private fun extractNodeId(
        identifiers: JSONArray
    ): Pair<String, String>? {

        for (
            i in 0 until identifiers.length()
        ) {

            val pair =
                identifiers.optJSONArray(i)
                    ?: continue

            if (
                pair.length() < 2
            ) {
                continue
            }

            val domain =
                pair.optString(0)

            val value =
                pair.optString(1)

            if (
                domain != "matter" ||
                !value.startsWith(
                    "deviceid_"
                )
            ) {
                continue
            }

            val stripped =
                value.removePrefix(
                    "deviceid_"
                )

            val parts =
                stripped.split(
                    "-"
                )

            if (
                parts.size < 2
            ) {
                continue
            }

            val nodeHex =
                parts[1]
                    .uppercase()

            return try {

                val decimal =
                    BigInteger(
                        nodeHex,
                        16
                    ).toString()

                Pair(
                    decimal,
                    "0x$nodeHex"
                )

            } catch (
                ignored: Throwable
            ) {

                null
            }
        }

        return null
    }

    private fun websocketUrl(
        baseUrl: String
    ): String {

        val clean =
            baseUrl.trimEnd(
                '/'
            )

        return when {

            clean.startsWith(
                "https://",
                ignoreCase = true
            ) ->

                "wss://" +
                    clean.removePrefix(
                        "https://"
                    ) +
                    "/api/websocket"

            clean.startsWith(
                "http://",
                ignoreCase = true
            ) ->

                "ws://" +
                    clean.removePrefix(
                        "http://"
                    ) +
                    "/api/websocket"

            else ->

                "$clean/api/websocket"
        }
    }
}