package com.nick.matterdiag

import java.net.HttpURLConnection
import java.net.URL

class HomeAssistantClient(
    private val localUrl: String,
    private val remoteUrl: String
) {

    data class Result(
        val success: Boolean,
        val route: String,
        val httpCode: Int?,
        val message: String
    )

    fun testConnection(
        token: String
    ): Result {

        val local =
            testOne(
                baseUrl = localUrl,
                route = "LOCAL",
                token = token
            )

        if (local.success) {
            return local
        }

        /*
         * If HA answered locally with 401,
         * the connection worked but the token is wrong.
         * No need to try Nabu Casa in that case.
         */
        if (local.httpCode == 401) {
            return local
        }

        val remote =
            testOne(
                baseUrl = remoteUrl,
                route = "NABU CASA",
                token = token
            )

        if (remote.success) {
            return remote
        }

        if (remote.httpCode == 401) {
            return remote
        }

        return Result(
            success = false,
            route = "NONE",
            httpCode = remote.httpCode,
            message =
                "Local connection failed: ${local.message}\n" +
                    "Nabu Casa connection failed: ${remote.message}"
        )
    }

    private fun testOne(
        baseUrl: String,
        route: String,
        token: String
    ): Result {

        var connection: HttpURLConnection? =
            null

        return try {

            val endpoint =
                URL(
                    "${baseUrl.trimEnd('/')}/api/"
                )

            connection =
                endpoint.openConnection()
                    as HttpURLConnection

            connection.requestMethod =
                "GET"

            connection.connectTimeout =
                3500

            connection.readTimeout =
                5000

            connection.instanceFollowRedirects =
                true

            connection.setRequestProperty(
                "Authorization",
                "Bearer $token"
            )

            connection.setRequestProperty(
                "Content-Type",
                "application/json"
            )

            val responseCode =
                connection.responseCode

            when {

                responseCode in 200..299 -> {

                    Result(
                        success = true,
                        route = route,
                        httpCode = responseCode,
                        message =
                            "Home Assistant API healthy."
                    )
                }

                responseCode == 401 -> {

                    Result(
                        success = false,
                        route = route,
                        httpCode = responseCode,
                        message =
                            "Home Assistant rejected the access token."
                    )
                }

                else -> {

                    Result(
                        success = false,
                        route = route,
                        httpCode = responseCode,
                        message =
                            "Home Assistant returned HTTP $responseCode."
                    )
                }
            }

        } catch (
            t: Throwable
        ) {

            Result(
                success = false,
                route = route,
                httpCode = null,
                message =
                    "${t.javaClass.simpleName}: " +
                        "${t.message ?: "No message"}"
            )

        } finally {

            connection?.disconnect()
        }
    }
}