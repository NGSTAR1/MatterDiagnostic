package com.nick.matterdiag

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class MatterServerClient(
    private val websocketUrl: String
) {

    data class DiagnosticResult(
        val success: Boolean,
        val serverConnected: Boolean,
        val schemaVersion: Int?,
        val serverSdkVersion: String?,
        val nodeId: Long,
        val nodeAvailable: Boolean?,
        val commissioned: String?,
        val lastInterview: String?,
        val addresses: List<String>,
        val pingResults: Map<String, Boolean>,
        val conclusion: String,
        val error: String?,
        val cachedFabricAttributes: Map<String, Int> = emptyMap()
    )

    private val client =
        OkHttpClient.Builder()
            .connectTimeout(
                6,
                TimeUnit.SECONDS
            )
            .readTimeout(
                0,
                TimeUnit.MILLISECONDS
            )
            .build()

    fun diagnoseNode(
        nodeId: Long,
        attempts: Int = 2
    ): DiagnosticResult {

        val latch =
            CountDownLatch(1)

        val finalResult =
            AtomicReference<DiagnosticResult>()

        var schemaVersion: Int? =
            null

        var sdkVersion: String? =
            null

        var nodeAvailable: Boolean? =
            null

        var commissioned: String? =
            null

        var lastInterview: String? =
            null

        var addresses =
            emptyList<String>()

        var greetingReceived =
            false

        // Cached Operational Credentials attributes, not a live CASE test.
        // Never store fabric certificates, keys or credential lists.
        val cachedFabricAttributes = AtomicReference<Map<String, Int>>(emptyMap())

        val request =
            Request.Builder()
                .url(
                    websocketUrl
                )
                .build()

        lateinit var socket:
            WebSocket

        fun finish(
            result: DiagnosticResult
        ) {

            if (
                finalResult.compareAndSet(
                    null,
                    result.copy(cachedFabricAttributes = cachedFabricAttributes.get())
                )
            ) {

                latch.countDown()

                try {

                    socket.close(
                        1000,
                        "Diagnostic complete"
                    )

                } catch (
                    ignored: Throwable
                ) {
                }
            }
        }

        fun sendGetNode(
            webSocket: WebSocket
        ) {

            val command =
                JSONObject()
                    .put(
                        "message_id",
                        "node"
                    )
                    .put(
                        "command",
                        "get_node"
                    )
                    .put(
                        "args",
                        JSONObject()
                            .put(
                                "node_id",
                                nodeId
                            )
                    )

            webSocket.send(
                command.toString()
            )
        }

        fun sendGetAddresses(
            webSocket: WebSocket
        ) {

            val command =
                JSONObject()
                    .put(
                        "message_id",
                        "addresses"
                    )
                    .put(
                        "command",
                        "get_node_ip_addresses"
                    )
                    .put(
                        "args",
                        JSONObject()
                            .put(
                                "node_id",
                                nodeId
                            )
                            .put(
                                "prefer_cache",
                                false
                            )
                            .put(
                                "scoped",
                                true
                            )
                    )

            webSocket.send(
                command.toString()
            )
        }

        fun sendPing(
            webSocket: WebSocket
        ) {

            val command =
                JSONObject()
                    .put(
                        "message_id",
                        "ping"
                    )
                    .put(
                        "command",
                        "ping_node"
                    )
                    .put(
                        "args",
                        JSONObject()
                            .put(
                                "node_id",
                                nodeId
                            )
                            .put(
                                "attempts",
                                attempts
                            )
                    )

            webSocket.send(
                command.toString()
            )
        }

        socket =
            client.newWebSocket(
                request,
                object :
                    WebSocketListener() {

                    override fun onOpen(
                        webSocket: WebSocket,
                        response: Response
                    ) {

                        /*
                         * Do not send anything yet.
                         *
                         * Matter Server sends server_info
                         * immediately after connection.
                         */
                    }

                    override fun onMessage(
                        webSocket: WebSocket,
                        text: String
                    ) {

                        try {

                            val json =
                                JSONObject(
                                    text
                                )

                            // ---------------------------------
                            // Initial Matter Server greeting
                            // ---------------------------------

                            if (
                                !greetingReceived &&
                                !json.has(
                                    "message_id"
                                ) &&
                                json.has(
                                    "schema_version"
                                )
                            ) {

                                greetingReceived =
                                    true

                                schemaVersion =
                                    json.optInt(
                                        "schema_version"
                                    )

                                sdkVersion =
                                    json.optString(
                                        "sdk_version"
                                    ).takeIf {
                                        it.isNotBlank()
                                    }

                                sendGetNode(
                                    webSocket
                                )

                                return
                            }

                            // Ignore server events for this
                            // short diagnostic connection.

                            if (
                                json.has(
                                    "event"
                                )
                            ) {

                                return
                            }

                            val messageId =
                                json.optString(
                                    "message_id"
                                )

                            if (
                                messageId.isBlank()
                            ) {

                                return
                            }

                            // ---------------------------------
                            // Server command error
                            // ---------------------------------

                            if (
                                json.has(
                                    "error_code"
                                )
                            ) {

                                val details =
                                    json.optString(
                                        "details"
                                    ).ifBlank {
                                        "Matter Server returned an error."
                                    }

                                finish(
                                    DiagnosticResult(
                                        success =
                                            false,

                                        serverConnected =
                                            true,

                                        schemaVersion =
                                            schemaVersion,

                                        serverSdkVersion =
                                            sdkVersion,

                                        nodeId =
                                            nodeId,

                                        nodeAvailable =
                                            nodeAvailable,

                                        commissioned =
                                            commissioned,

                                        lastInterview =
                                            lastInterview,

                                        addresses =
                                            addresses,

                                        pingResults =
                                            emptyMap(),

                                        conclusion =
                                            "Matter Server command failed.",

                                        error =
                                            "$messageId: $details"
                                    )
                                )

                                return
                            }

                            // ---------------------------------
                            // Get node
                            // ---------------------------------

                            if (
                                messageId ==
                                "node"
                            ) {

                                val node =
                                    json.optJSONObject(
                                        "result"
                                    )

                                if (
                                    node == null
                                ) {

                                    finish(
                                        DiagnosticResult(
                                            success =
                                                false,

                                            serverConnected =
                                                true,

                                            schemaVersion =
                                                schemaVersion,

                                            serverSdkVersion =
                                                sdkVersion,

                                            nodeId =
                                                nodeId,

                                            nodeAvailable =
                                                null,

                                            commissioned =
                                                null,

                                            lastInterview =
                                                null,

                                            addresses =
                                                emptyList(),

                                            pingResults =
                                                emptyMap(),

                                            conclusion =
                                                "Node data was not returned.",

                                            error =
                                                "get_node returned no object."
                                        )
                                    )

                                    return
                                }

                                val attributes = node.optJSONObject("attributes")
                                val fabricFields = mapOf(
                                    "Commissioned fabrics" to "0/62/3",
                                    "Supported fabrics" to "0/62/2",
                                    "Current fabric index" to "0/62/5"
                                )
                                cachedFabricAttributes.set(
                                    fabricFields.mapNotNull { (label, path) ->
                                        attributes?.opt(path)?.toString()?.toIntOrNull()
                                            ?.takeIf { it in 0..254 }
                                            ?.let { label to it }
                                    }.toMap()
                                )

                                nodeAvailable =
                                    if (
                                        node.has(
                                            "available"
                                        )
                                    ) {

                                        node.optBoolean(
                                            "available"
                                        )

                                    } else {

                                        null
                                    }

                                commissioned =
                                    node.optString(
                                        "date_commissioned"
                                    ).takeIf {
                                        it.isNotBlank()
                                    }

                                lastInterview =
                                    node.optString(
                                        "last_interview"
                                    ).takeIf {
                                        it.isNotBlank()
                                    }

                                val schema =
                                    schemaVersion
                                        ?: 0

                                if (
                                    schema >= 8
                                ) {

                                    sendGetAddresses(
                                        webSocket
                                    )

                                } else {

                                    /*
                                     * Older servers do not have
                                     * get_node_ip_addresses.
                                     *
                                     * ping_node itself still works.
                                     */
                                    sendPing(
                                        webSocket
                                    )
                                }

                                return
                            }

                            // ---------------------------------
                            // Get scoped IP addresses
                            // ---------------------------------

                            if (
                                messageId ==
                                "addresses"
                            ) {

                                val array =
                                    json.optJSONArray(
                                        "result"
                                    ) ?: JSONArray()

                                val found =
                                    mutableListOf<String>()

                                for (
                                    i in 0 until
                                        array.length()
                                ) {

                                    val address =
                                        array.optString(
                                            i
                                        )

                                    if (
                                        address.isNotBlank()
                                    ) {

                                        found.add(
                                            address
                                        )
                                    }
                                }

                                addresses =
                                    found

                                sendPing(
                                    webSocket
                                )

                                return
                            }

                            // ---------------------------------
                            // Ping results
                            // ---------------------------------

                            if (
                                messageId ==
                                "ping"
                            ) {

                                val result =
                                    json.optJSONObject(
                                        "result"
                                    )

                                val pings =
                                    linkedMapOf<String, Boolean>()

                                if (
                                    result != null
                                ) {

                                    val keys =
                                        result.keys()

                                    while (
                                        keys.hasNext()
                                    ) {

                                        val address =
                                            keys.next()

                                        pings[address] =
                                            result.optBoolean(
                                                address,
                                                false
                                            )
                                    }
                                }

                                val anyPingWorks =
                                    pings.values.any {
                                        it
                                    }

                                val allPingWorks =
                                    pings.isNotEmpty() &&
                                        pings.values.all {
                                            it
                                        }

                                val conclusion =
                                    when {

                                        pings.isEmpty() ->
                                            "No ping results returned. Network reachability is unconfirmed; Matter availability is reported separately."

                                        nodeAvailable ==
                                            true &&
                                            anyPingWorks ->

                                            "Matter Server sees the node online and network-reachable."

                                        nodeAvailable ==
                                            true &&
                                            !anyPingWorks ->

                                            "Matter node is marked available, but direct IP ping failed. This points toward an address/discovery or network-path issue."

                                        nodeAvailable ==
                                            false &&
                                            anyPingWorks ->

                                            "IMPORTANT: The device is network-reachable, but Matter Server marks the node offline. This points toward the Matter secure session/subscription layer rather than basic Wi-Fi connectivity."

                                        nodeAvailable ==
                                            false &&
                                            !anyPingWorks ->

                                            "Matter Server marks the node offline and cannot ping its known addresses. This points toward IPv6/mDNS/addressing or local network reachability."

                                        allPingWorks ->

                                            "All known Matter addresses responded."

                                        anyPingWorks ->

                                            "At least one Matter address responded, but Matter Server availability could not be determined."

                                        else ->

                                            "Known Matter addresses did not respond."
                                    }

                                finish(
                                    DiagnosticResult(
                                        success =
                                            true,

                                        serverConnected =
                                            true,

                                        schemaVersion =
                                            schemaVersion,

                                        serverSdkVersion =
                                            sdkVersion,

                                        nodeId =
                                            nodeId,

                                        nodeAvailable =
                                            nodeAvailable,

                                        commissioned =
                                            commissioned,

                                        lastInterview =
                                            lastInterview,

                                        addresses =
                                            addresses,

                                        pingResults =
                                            pings,

                                        conclusion =
                                            conclusion,

                                        error =
                                            null
                                    )
                                )
                            }

                        } catch (
                            t: Throwable
                        ) {

                            finish(
                                DiagnosticResult(
                                    success =
                                        false,

                                    serverConnected =
                                        true,

                                    schemaVersion =
                                        schemaVersion,

                                    serverSdkVersion =
                                        sdkVersion,

                                    nodeId =
                                        nodeId,

                                    nodeAvailable =
                                        nodeAvailable,

                                    commissioned =
                                        commissioned,

                                    lastInterview =
                                        lastInterview,

                                    addresses =
                                        addresses,

                                    pingResults =
                                        emptyMap(),

                                    conclusion =
                                        "Unable to parse Matter Server response.",

                                    error =
                                        "${t.javaClass.simpleName}: " +
                                            "${t.message ?: "No message"}"
                                )
                            )
                        }
                    }

                    override fun onFailure(
                        webSocket: WebSocket,
                        t: Throwable,
                        response: Response?
                    ) {

                        finish(
                            DiagnosticResult(
                                success =
                                    false,

                                serverConnected =
                                    greetingReceived,

                                schemaVersion =
                                    schemaVersion,

                                serverSdkVersion =
                                    sdkVersion,

                                nodeId =
                                    nodeId,

                                nodeAvailable =
                                    nodeAvailable,

                                commissioned =
                                    commissioned,

                                lastInterview =
                                    lastInterview,

                                addresses =
                                    addresses,

                                pingResults =
                                    emptyMap(),

                                conclusion =
                                    "Could not complete direct Matter Server diagnostics.",

                                error =
                                    "${t.javaClass.simpleName}: " +
                                        "${t.message ?: "WebSocket failure"}"
                            )
                        )
                    }
                }
            )

        val finished = try {
            latch.await(30, TimeUnit.SECONDS)
        } catch (interrupted: InterruptedException) {
            socket.cancel()
            Thread.currentThread().interrupt()
            throw interrupted
        }

        if (
            !finished
        ) {

            socket.cancel()

            return DiagnosticResult(
                success =
                    false,

                serverConnected =
                    greetingReceived,

                schemaVersion =
                    schemaVersion,

                serverSdkVersion =
                    sdkVersion,

                nodeId =
                    nodeId,

                nodeAvailable =
                    nodeAvailable,

                commissioned =
                    commissioned,

                lastInterview =
                    lastInterview,

                addresses =
                    addresses,

                pingResults =
                    emptyMap(),

                conclusion =
                    "Matter Server diagnostic timed out.",

                error =
                    "No complete response within 30 seconds.",
                cachedFabricAttributes = cachedFabricAttributes.get()
            )
        }

        return finalResult.get()
            ?: DiagnosticResult(
                success =
                    false,

                serverConnected =
                    greetingReceived,

                schemaVersion =
                    schemaVersion,

                serverSdkVersion =
                    sdkVersion,

                nodeId =
                    nodeId,

                nodeAvailable =
                    nodeAvailable,

                commissioned =
                    commissioned,

                lastInterview =
                    lastInterview,

                addresses =
                    addresses,

                pingResults =
                    emptyMap(),

                conclusion =
                    "No diagnostic result returned.",

                error =
                    "Unknown Matter Server error."
            )
    }
}