package xyz.mcxross.ksui.grpc.unit

import com.google.protobuf.kotlin.FieldMask
import com.google.protobuf.kotlin.FieldMaskInternal
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.io.bytestring.ByteString
import kotlinx.rpc.grpc.server.GrpcServer
import kotlinx.rpc.registerService
import sui.rpc.v2.BatchGetObjectsRequest
import sui.rpc.v2.BatchGetObjectsResponse
import sui.rpc.v2.BatchGetObjectsResponseInternal
import sui.rpc.v2.BatchGetTransactionsRequest
import sui.rpc.v2.BatchGetTransactionsResponse
import sui.rpc.v2.BatchGetTransactionsResponseInternal
import sui.rpc.v2.ExecuteTransactionRequest
import sui.rpc.v2.ExecuteTransactionRequestInternal
import sui.rpc.v2.ExecuteTransactionResponse
import sui.rpc.v2.ExecuteTransactionResponseInternal
import sui.rpc.v2.GetCheckpointRequest
import sui.rpc.v2.GetCheckpointResponse
import sui.rpc.v2.GetCheckpointResponseInternal
import sui.rpc.v2.GetEpochRequest
import sui.rpc.v2.GetEpochResponse
import sui.rpc.v2.GetEpochResponseInternal
import sui.rpc.v2.GetObjectRequest
import sui.rpc.v2.GetObjectRequestInternal
import sui.rpc.v2.GetObjectResponse
import sui.rpc.v2.GetObjectResponseInternal
import sui.rpc.v2.GetProtocolConfigRequest
import sui.rpc.v2.GetProtocolConfigResponse
import sui.rpc.v2.GetProtocolConfigResponseInternal
import sui.rpc.v2.GetServiceInfoRequest
import sui.rpc.v2.GetServiceInfoResponse
import sui.rpc.v2.GetServiceInfoResponseInternal
import sui.rpc.v2.GetTransactionRequest
import sui.rpc.v2.GetTransactionRequestInternal
import sui.rpc.v2.GetTransactionResponse
import sui.rpc.v2.GetTransactionResponseInternal
import sui.rpc.v2.LedgerService
import sui.rpc.v2.ListCheckpointsRequest
import sui.rpc.v2.ListCheckpointsResponse
import sui.rpc.v2.ListEventsRequest
import sui.rpc.v2.ListEventsResponse
import sui.rpc.v2.ListObjectVersionsRequest
import sui.rpc.v2.ListObjectVersionsResponse
import sui.rpc.v2.ListTransactionsRequest
import sui.rpc.v2.ListTransactionsResponse
import sui.rpc.v2.SimulateTransactionRequest
import sui.rpc.v2.SimulateTransactionRequestInternal
import sui.rpc.v2.SimulateTransactionResponse
import sui.rpc.v2.SimulateTransactionResponseInternal
import sui.rpc.v2.TransactionExecutionService
import xyz.mcxross.ksui.core.model.CheckpointId
import xyz.mcxross.ksui.grpc.SuiGrpcClient
import xyz.mcxross.ksui.grpc.internal.asGrpcSignature
import xyz.mcxross.ksui.grpc.internal.asGrpcTransaction

private fun mask(vararg paths: String): FieldMask =
  FieldMaskInternal().apply { this.paths = paths.toList() }

private class RecordingLedgerService : LedgerService {
  lateinit var transactionRequest: GetTransactionRequest
  lateinit var batchRequest: BatchGetTransactionsRequest
  lateinit var objectRequest: GetObjectRequest
  lateinit var batchObjectsRequest: BatchGetObjectsRequest
  lateinit var checkpointRequest: GetCheckpointRequest
  lateinit var epochRequest: GetEpochRequest
  var serviceInfoCalls = 0

  override suspend fun GetTransaction(message: GetTransactionRequest): GetTransactionResponse {
    transactionRequest = message
    return GetTransactionResponseInternal()
  }

  override suspend fun BatchGetTransactions(
    message: BatchGetTransactionsRequest,
  ): BatchGetTransactionsResponse {
    batchRequest = message
    return BatchGetTransactionsResponseInternal()
  }

  override suspend fun GetServiceInfo(message: GetServiceInfoRequest): GetServiceInfoResponse {
    serviceInfoCalls++
    return GetServiceInfoResponseInternal()
  }

  override suspend fun GetObject(message: GetObjectRequest): GetObjectResponse {
    objectRequest = message
    return GetObjectResponseInternal()
  }

  override suspend fun BatchGetObjects(message: BatchGetObjectsRequest): BatchGetObjectsResponse {
    batchObjectsRequest = message
    return BatchGetObjectsResponseInternal()
  }

  override suspend fun GetCheckpoint(message: GetCheckpointRequest): GetCheckpointResponse {
    checkpointRequest = message
    return GetCheckpointResponseInternal()
  }

  override suspend fun GetEpoch(message: GetEpochRequest): GetEpochResponse {
    epochRequest = message
    return GetEpochResponseInternal()
  }

  override fun ListObjectVersions(
    message: ListObjectVersionsRequest,
  ): Flow<ListObjectVersionsResponse> = emptyFlow()

  override suspend fun GetProtocolConfig(
    message: GetProtocolConfigRequest,
  ): GetProtocolConfigResponse = GetProtocolConfigResponseInternal()

  override fun ListCheckpoints(message: ListCheckpointsRequest): Flow<ListCheckpointsResponse> =
    emptyFlow()

  override fun ListTransactions(message: ListTransactionsRequest): Flow<ListTransactionsResponse> =
    emptyFlow()

  override fun ListEvents(message: ListEventsRequest): Flow<ListEventsResponse> = emptyFlow()
}

private class RecordingTransactionExecutionService : TransactionExecutionService {
  lateinit var executeRequest: ExecuteTransactionRequest
  lateinit var simulateRequest: SimulateTransactionRequest

  override suspend fun ExecuteTransaction(
    message: ExecuteTransactionRequest,
  ): ExecuteTransactionResponse {
    executeRequest = message
    return ExecuteTransactionResponseInternal()
  }

  override suspend fun SimulateTransaction(
    message: SimulateTransactionRequest,
  ): SimulateTransactionResponse {
    simulateRequest = message
    return SimulateTransactionResponseInternal()
  }
}

class GrpcTransactionServiceTest :
  StringSpec({
    "transaction service builds every request overload and optional field" {
      val ledger = RecordingLedgerService()
      val execution = RecordingTransactionExecutionService()
      val port = unusedTcpPort()
      val server =
        GrpcServer(port) {
            services {
              registerService<LedgerService> { ledger }
              registerService<TransactionExecutionService> { execution }
            }
          }
          .start()
      val client = SuiGrpcClient.connect("localhost", port, usePlaintext = true)

      try {
        val readMask = mask("digest", "effects.status")

        client.getTransaction("digest-1", readMask).unwrap()
        ledger.transactionRequest.digest shouldBe "digest-1"
        ledger.transactionRequest.readMask.paths shouldBe listOf("digest", "effects.status")

        client
          .getTransaction(GetTransactionRequestInternal().apply { digest = "digest-2" })
          .unwrap()
        ledger.transactionRequest.digest shouldBe "digest-2"
        ledger.transactionRequest.readMask.paths shouldBe emptyList()

        client.batchGetTransactions(listOf("a", "b"), readMask).unwrap()
        ledger.batchRequest.digests shouldBe listOf("a", "b")
        ledger.batchRequest.readMask.paths shouldBe listOf("digest", "effects.status")

        client.getServiceInfo().unwrap()
        ledger.serviceInfoCalls shouldBe 1

        client.getObject("0x1", 7u, readMask).unwrap()
        ledger.objectRequest.objectId shouldBe "0x1"
        ledger.objectRequest.version shouldBe 7u
        ledger.objectRequest.readMask.paths shouldBe listOf("digest", "effects.status")

        val secondObject = GetObjectRequestInternal().apply { objectId = "0x2" }
        client.getObject(secondObject).unwrap()
        ledger.objectRequest.objectId shouldBe "0x2"

        client.batchGetObjects(listOf(secondObject), readMask).unwrap()
        ledger.batchObjectsRequest.requests shouldBe listOf(secondObject)
        ledger.batchObjectsRequest.readMask.paths shouldBe listOf("digest", "effects.status")

        client.getCheckpoint(CheckpointId(sequenceNumber = 9), readMask).unwrap()
        ledger.checkpointRequest.checkpointId shouldBe
          GetCheckpointRequest.CheckpointId.SequenceNumber(9u)
        ledger.checkpointRequest.readMask.paths shouldBe listOf("digest", "effects.status")

        client.getEpoch(12u, readMask).unwrap()
        ledger.epochRequest.epoch shouldBe 12u
        ledger.epochRequest.readMask.paths shouldBe listOf("digest", "effects.status")

        val transactionBytes = byteArrayOf(1, 2, 3)
        val signatureBytes = byteArrayOf(4, 5, 6)
        client.executeTransaction(transactionBytes, listOf(signatureBytes), readMask).unwrap()
        execution.executeRequest.transaction.bcs.value shouldBe ByteString(transactionBytes)
        execution.executeRequest.signatures.single().bcs.value shouldBe ByteString(signatureBytes)
        execution.executeRequest.readMask.paths shouldBe listOf("digest", "effects.status")

        val transaction = byteArrayOf(7, 8).asGrpcTransaction()
        val signature = byteArrayOf(9).asGrpcSignature()
        client.executeTransaction(transaction, listOf(signature)).unwrap()
        execution.executeRequest.transaction shouldBe transaction
        execution.executeRequest.signatures shouldBe listOf(signature)
        execution.executeRequest.readMask.paths shouldBe emptyList()

        client
          .executeTransaction(
            ExecuteTransactionRequestInternal().apply { this.transaction = transaction },
          )
          .unwrap()
        execution.executeRequest.transaction shouldBe transaction

        client
          .simulateTransaction(
            transactionBytes,
            readMask,
            SimulateTransactionRequest.TransactionChecks.DISABLED,
            true,
          )
          .unwrap()
        execution.simulateRequest.transaction.bcs.value shouldBe ByteString(transactionBytes)
        execution.simulateRequest.readMask.paths shouldBe listOf("digest", "effects.status")
        execution.simulateRequest.checks shouldBe
          SimulateTransactionRequest.TransactionChecks.DISABLED
        execution.simulateRequest.doGasSelection shouldBe true

        client.simulateTransaction(transaction).unwrap()
        execution.simulateRequest.transaction shouldBe transaction
        execution.simulateRequest.readMask.paths shouldBe emptyList()
        execution.simulateRequest.checks shouldBe null
        execution.simulateRequest.doGasSelection shouldBe null

        client
          .simulateTransaction(
            SimulateTransactionRequestInternal().apply { this.transaction = transaction },
          )
          .unwrap()
        execution.simulateRequest.transaction shouldBe transaction
      } finally {
        client.close()
        server.shutdown()
        client.awaitTermination(2.seconds)
        server.awaitTermination(2.seconds)
      }
    }
  })
