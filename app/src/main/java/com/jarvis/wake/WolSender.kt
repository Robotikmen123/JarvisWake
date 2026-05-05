package com.jarvis.wake

import android.util.Log
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

object WolSender {

    private const val TAG = "WolSender"

    fun send(mac: String, broadcastIp: String = "255.255.255.255") {
        try {
            val cleaned = mac.replace(":", "").replace("-", "").replace(".", "").trim()
            require(cleaned.length == 12) { "Invalid MAC: $mac" }

            val macBytes = ByteArray(6) {
                cleaned.substring(it * 2, it * 2 + 2).toInt(16).toByte()
            }
            // 6 x 0xFF + MAC x 16 = 102 bytes
            val packet = ByteArray(6 + 16 * 6)
            for (i in 0 until 6) packet[i] = 0xFF.toByte()
            for (i in 0 until 16) {
                System.arraycopy(macBytes, 0, packet, 6 + i * 6, 6)
            }

            val socket = DatagramSocket()
            socket.broadcast = true
            try {
                // Common WoL ports: 7 and 9. Both broadcast addresses.
                val targets = listOf("255.255.255.255", broadcastIp).distinct()
                for (addr in targets) {
                    val ina = InetAddress.getByName(addr)
                    for (port in listOf(7, 9)) {
                        socket.send(DatagramPacket(packet, packet.size, ina, port))
                    }
                }
            } finally {
                socket.close()
            }
            Log.i(TAG, "Magic packet sent to $mac via $broadcastIp")
        } catch (e: Exception) {
            Log.e(TAG, "WoL send failed: ${e.message}", e)
        }
    }
}
