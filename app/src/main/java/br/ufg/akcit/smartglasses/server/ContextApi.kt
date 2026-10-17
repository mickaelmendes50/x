package br.ufg.akcit.smartglasses.server

import android.util.Log
import com.metaglass.proto.ContextGrpcKt
import com.metaglass.proto.PushContextRequest
import com.metaglass.proto.StreamContextRequest
import com.metaglass.proto.StreamContextResponse
import com.metaglass.proto.pushContextRequest
import kotlinx.coroutines.flow.Flow

class ContextApi(private val channelProvider: GrpcChannelProvider) {
  companion object {
    private const val TAG = "IAGlasses:ContextApi"
  }

  /**
   * Opens the bidirectional streaming RPC for always-on ambient context collection.
   *
   * @param requests Stream of [StreamContextRequest]s. The first request must carry the sessionId.
   * @return Stream of [StreamContextResponse]s emitted each time a server window closes.
   */
  suspend fun streamContext(requests: Flow<StreamContextRequest>): Flow<StreamContextResponse> {
    Log.i(TAG, "Opening StreamContext bidirectional gRPC stream")
    val stub = ContextGrpcKt.ContextCoroutineStub(channelProvider.currentChannel())
    return stub.streamContext(requests)
  }

  /**
   * Unary push of a single context fragment (e.g. episodic marker).
   */
  suspend fun pushContext(sessionId: String, request: PushContextRequest): String {
    val stub = ContextGrpcKt.ContextCoroutineStub(channelProvider.currentChannel())
    val response = stub.pushContext(request)
    response.status.requireOk("PushContext")
    return response.contextId
  }
}
