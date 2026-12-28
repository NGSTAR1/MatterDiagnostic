package com.nick.matterdiag

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Read-only probes. No commissioning, writes, subscription changes or resets. */
class AdvancedMatterDiagnostics(private val websocketUrl: String) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS).readTimeout(0, TimeUnit.MILLISECONDS).build()

    private data class Reply(val result: Any? = null, val error: String? = null)

    private fun request(command: String, args: JSONObject): Reply {
        val latch = CountDownLatch(1)
        val response = AtomicReference<Reply>()
        fun complete(reply: Reply) {
            if (response.compareAndSet(null, reply)) latch.countDown()
        }
        val socket = client.newWebSocket(Request.Builder().url(websocketUrl).build(),
            object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, text: String) {
                    try {
                        val json = JSONObject(text)
                        if (!json.has("message_id") && json.has("schema_version")) {
                            if (!webSocket.send(JSONObject().put("message_id", "probe")
                                    .put("command", command).put("args", args).toString()))
                                complete(Reply(error = "Command could not be sent"))
                        } else if (json.optString("message_id") == "probe") {
                            if (json.has("error_code")) {
                                val detail = json.optString("details").ifBlank { json.optString("message") }
                                complete(Reply(error = "code ${json.optString("error_code")}: ${detail.take(300)}"))
                            } else if (json.has("result")) {
                                complete(Reply(result = json.opt("result")))
                            } else complete(Reply(error = "No result returned"))
                        }
                    } catch (e: Exception) {
                        complete(Reply(error = "Invalid server response: ${e.javaClass.simpleName}"))
                    }
                }
                override fun onFailure(webSocket: WebSocket, t: Throwable, response: okhttp3.Response?) {
                    complete(Reply(error = "WebSocket failure: ${t.javaClass.simpleName}"))
                }
                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    complete(Reply(error = "WebSocket closed ($code)"))
                }
            })
        return try {
            if (latch.await(12, TimeUnit.SECONDS)) response.get()
                ?: Reply(error = "No response") else Reply(error = "Timed out (12 s)")
        } finally { socket.cancel() }
    }

    fun inspect(nodeId: Long): String {
        val args = { JSONObject().put("node_id", nodeId) }
        val node = request("get_node", args())
        val attributes = (node.result as? JSONObject)?.optJSONObject("attributes")
        val paths = attributes?.keys()?.asSequence()?.toList().orEmpty()
        // Only inspect non-sensitive, standard diagnostic attributes actually present.
        val chosen = paths.filter {
            it.matches(Regex("[0-9]+/(6/0|51/[123]|54/4)"))
        }.sorted().take(8)
        val cached = request("get_node_ip_addresses", args().put("prefer_cache", true).put("scoped", true))
        val fresh = request("get_node_ip_addresses", args().put("prefer_cache", false).put("scoped", true))
        val read = if (chosen.isEmpty()) null else request("read",
            args().put("attribute_paths", JSONArray(chosen)))
        fun addresses(reply: Reply): String {
            if (reply.error != null) return "Error: ${reply.error}"
            val array = reply.result as? JSONArray ?: return "Unexpected response"
            return (0 until array.length()).map { array.optString(it) }
                .filter { it.isNotBlank() }.joinToString(", ").ifBlank { "None returned" }
        }
        return buildString {
            append("Node $nodeId — server address and session probes\n")
            append("Cached-preferred addresses: ${addresses(cached)}\n")
            append("Refreshed addresses: ${addresses(fresh)}\n")
            append("These are server-reported addresses, not a packet capture.\n")
            val available = (node.result as? JSONObject)?.opt("available")
            append("Server availability: ${available ?: "Unknown"}\n")
            node.error?.let { append("Node query error: $it\n") }
            append("\nLIVE ATTRIBUTE REQUEST\n")
            if (read == null) append("No supported cached diagnostic paths found.\n")
            else if (read.error != null) {
                append("Server rejected/failed read: ${read.error}\n")
                append("A failed read does not alone establish a CASE failure.\n")
            } else {
                val payload = read.result as? JSONObject
                val values = payload?.optJSONObject("attributes")
                val statuses = payload?.optJSONObject("attribute_status")
                for (path in chosen) {
                    val value = values?.opt(path)
                    append("$path: cached=${attributes?.opt(path) ?: "not exposed"}; returned=${value ?: "not returned"}; status=${statuses?.opt(path) ?: "not exposed"}\n")
                }
                append(if (chosen.any { values?.has(it) == true })
                    "Server returned requested attribute data. This is evidence of a read response, not a direct CASE handshake trace.\n"
                    else "No requested values returned; session unconfirmed.\n")
            }
        }
    }

    /** Brief passive window on existing automatic-subscription events (no new Matter subscription). */
    fun observeEvents(nodeIds: Set<Long>, durationMs: Long = 8000L): String {
        val ready = CountDownLatch(1)
        val error = AtomicReference<String>()
        val events = java.util.Collections.synchronizedList(mutableListOf<String>())
        fun add(line: String) = synchronized(events) {
            if (events.size < 40) events.add(line)
        }
        val socket = client.newWebSocket(Request.Builder().url(websocketUrl).build(),
            object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, text: String) {
                    try {
                        val json = JSONObject(text)
                        if (!json.has("message_id") && json.has("schema_version")) {
                            if (!webSocket.send(JSONObject().put("message_id", "listen")
                                    .put("command", "start_listening").toString())) {
                                error.set("Could not start listening"); ready.countDown()
                            }
                        } else if (json.optString("message_id") == "listen") {
                            if (json.has("error_code")) error.set("Listen code ${json.optString("error_code")}")
                            ready.countDown()
                        } else {
                            val data = json.opt("data")
                            when (json.optString("event")) {
                                "node_updated" -> {
                                    val node = data as? JSONObject ?: return
                                    val id = node.optLong("node_id", -1)
                                    if (id in nodeIds) add("Node $id updated; available=${node.opt("available")}")
                                }
                                "attribute_updated" -> {
                                    val array = data as? JSONArray ?: return
                                    val id = array.optLong(0, -1)
                                    if (id in nodeIds) add("Node $id attribute update ${array.optString(1)}")
                                }
                                "server_shutdown" -> add("Matter Server shutdown event")
                            }
                        }
                    } catch (e: Exception) { error.set("Event parse: ${e.javaClass.simpleName}") }
                }
                override fun onFailure(webSocket: WebSocket, t: Throwable, response: okhttp3.Response?) {
                    error.set("Listener failure: ${t.javaClass.simpleName}"); ready.countDown()
                }
                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    error.set("Listener closed ($code)"); ready.countDown()
                }
            })
        return try {
            if (!ready.await(6, TimeUnit.SECONDS)) error.set("Listener start timed out")
            if (error.get() == null) Thread.sleep(durationMs)
            synchronized(events) {
                buildString {
                    append("Passive Matter event window (${durationMs / 1000}s; does not prove subscription health)\n")
                    error.get()?.let { append("$it\n") }
                    append(events.joinToString("\n").ifBlank { "No matching events observed" })
                }
            }
        } finally { socket.cancel() }
    }

    companion object {
        /** Phone-side operational DNS-SD observation; no pairing or resolution of unrelated services. */
        fun observeMdns(context: Context, nodeIds: Set<Long>): Map<Long, String> {
            val manager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
                ?: return nodeIds.associateWith { "DNS-SD unavailable" }
            val found = java.util.Collections.synchronizedSet(mutableSetOf<Long>())
            val error = AtomicReference<String>()
            val started = CountDownLatch(1)
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(serviceType: String) { started.countDown() }
                override fun onDiscoveryStopped(serviceType: String) {}
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    error.set("Discovery failed ($errorCode)"); started.countDown()
                }
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
                override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    val suffix = serviceInfo.serviceName.substringAfterLast('-').uppercase(Locale.ROOT)
                    nodeIds.forEach { id ->
                        if (suffix == String.format(Locale.ROOT, "%016X", id)) found.add(id)
                    }
                }
            }
            var requested = false
            try {
                manager.discoverServices("_matter._tcp.", NsdManager.PROTOCOL_DNS_SD, listener)
                requested = true
                if (!started.await(4, TimeUnit.SECONDS)) error.set("DNS-SD start timed out")
                if (error.get() == null) Thread.sleep(6000)
            } catch (e: Exception) {
                error.set("DNS-SD: ${e.javaClass.simpleName}")
            } finally {
                if (requested) try { manager.stopServiceDiscovery(listener) } catch (_: Exception) {}
            }
            return nodeIds.associateWith { id ->
                error.get() ?: if (id in found) "Operational name observed (node suffix match only)"
                    else "Not observed in 6 s; absence is not proof of failure"
            }
        }

        /** One fresh HA state snapshot, filtered immediately to selected device entities. */
        fun entitySnapshot(localUrl: String, token: String, ids: Set<String>): String {
            if (ids.isEmpty()) return "No entity IDs selected"
            if (token.isBlank()) return "Home Assistant token required"
            var connection: HttpURLConnection? = null
            return try {
                connection = URL("${localUrl.trimEnd('/')}/api/states").openConnection() as HttpURLConnection
                connection.connectTimeout = 4000
                connection.readTimeout = 6000
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("Authorization", "Bearer $token")
                if (connection.responseCode != 200) "HA state request HTTP ${connection.responseCode}"
                else {
                    val states = JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
                    val rows = mutableMapOf<String, String>()
                    for (i in 0 until states.length()) {
                        val state = states.optJSONObject(i) ?: continue
                        val id = state.optString("entity_id")
                        if (id !in ids) continue
                        val unit = state.optJSONObject("attributes")?.optString("unit_of_measurement").orEmpty()
                        rows[id] = "${state.optString("state")} $unit • updated ${state.optString("last_updated", "unknown")}".trim()
                    }
                    ids.sorted().joinToString("\n") { "$it: ${rows[it] ?: "not returned"}" }
                }
            } catch (e: Exception) { "HA state request: ${e.javaClass.simpleName}" }
            finally { connection?.disconnect() }
        }
    }
}
