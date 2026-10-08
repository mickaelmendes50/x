package br.ufg.akcit.smartglasses.server

import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ServerConnectionTester {
  suspend fun testConnection(host: String, port: Int, timeoutMs: Int = 3000): Result<String> =
      withContext(Dispatchers.IO) {
        runCatching {
          Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), timeoutMs)
          }
          "Conectado com sucesso ao servidor ($host:$port)!"
        }
      }
}
