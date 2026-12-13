package com.example.waaibridge

import org.json.JSONArray
import org.json.JSONObject

class RelayClient(url: String, private val secret: String) {
    private val base = url.trim().trimEnd('/')
    private val h get() = mapOf("x-relay-secret" to secret)

    class Item(val id: String, val payload: JSONObject?)

    fun setup(verifyToken: String) {
        Net.postJson("$base/setup", JSONObject().put("verifyToken", verifyToken), h)
    }

    fun status(): JSONObject = Net.getJson("$base/status", h)

    fun poll(): List<Item> {
        val arr = Net.getJson("$base/poll", h).optJSONArray("items") ?: return emptyList()
        val out = mutableListOf<Item>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out += Item(o.getString("id"), runCatching { JSONObject(o.getString("body")) }.getOrNull())
        }
        return out
    }

    fun ack(ids: List<String>) {
        Net.postJson("$base/ack", JSONObject().put("ids", JSONArray(ids)), h)
    }
}
