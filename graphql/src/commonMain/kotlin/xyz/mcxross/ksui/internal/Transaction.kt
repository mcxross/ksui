/*
 * Copyright 2024 McXross
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package xyz.mcxross.ksui.internal

import com.apollographql.apollo.api.Optional
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import xyz.mcxross.bcs.Bcs
import xyz.mcxross.ksui.client.GraphqlRuntime
import xyz.mcxross.ksui.core.account.Account
import xyz.mcxross.ksui.core.crypto.Hash
import xyz.mcxross.ksui.core.crypto.SignatureScheme
import xyz.mcxross.ksui.core.crypto.hash
import xyz.mcxross.ksui.core.exception.E
import xyz.mcxross.ksui.core.exception.SdkErrorDetail
import xyz.mcxross.ksui.core.exception.SuiError
import xyz.mcxross.ksui.core.exception.SuiException
import xyz.mcxross.ksui.core.model.AccountAddress
import xyz.mcxross.ksui.core.model.Digest
import xyz.mcxross.ksui.core.model.ExecuteTransactionBlockResponseOptions
import xyz.mcxross.ksui.core.model.GasLessTransactionData
import xyz.mcxross.ksui.core.model.Intent
import xyz.mcxross.ksui.core.model.IntentMessage
import xyz.mcxross.ksui.core.model.ObjectDigest
import xyz.mcxross.ksui.core.model.ObjectReference
import xyz.mcxross.ksui.core.model.Reference
import xyz.mcxross.ksui.core.model.Result
import xyz.mcxross.ksui.core.model.SuiConfig
import xyz.mcxross.ksui.core.model.TransactionBlockResponseOptions
import xyz.mcxross.ksui.core.model.TransactionDataComposer
import xyz.mcxross.ksui.core.model.TransactionExpiration
import xyz.mcxross.ksui.core.model.content
import xyz.mcxross.ksui.core.model.with
import xyz.mcxross.ksui.core.ptb.ProgrammableTransaction
import xyz.mcxross.ksui.generated.DevInspectTransactionBlockQuery
import xyz.mcxross.ksui.generated.DryRunTransactionBlockQuery
import xyz.mcxross.ksui.generated.ExecuteTransactionBlockMutation
import xyz.mcxross.ksui.generated.GetTotalTransactionBlocksQuery
import xyz.mcxross.ksui.generated.GetTransactionBlockQuery
import xyz.mcxross.ksui.generated.PaginateTransactionBlockListsQuery
import xyz.mcxross.ksui.generated.QueryTransactionBlocksQuery
import xyz.mcxross.ksui.model.TransactionBlockFilter

internal suspend fun devInspectTransactionBlock(
  config: SuiConfig,
  txBytes: String,
  options: ExecuteTransactionBlockResponseOptions,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<DevInspectTransactionBlockQuery.Data?, SuiError> {
  val transactionInput = mapOf("bcs" to mapOf("value" to txBytes))

  return handleQuery {
      runtime.client(config)
        .query(
          DevInspectTransactionBlockQuery(
            transactionInput,
            showBalanceChanges = Optional.presentIfNotNull(options.showBalanceChanges),
            showEffects = Optional.presentIfNotNull(options.showEffects),
            showEvents = Optional.presentIfNotNull(options.showEvents),
            showObjectChanges = Optional.presentIfNotNull(options.showObjectChanges),
          )
        )
    }
    .toResult()
}

internal suspend fun dryRunTransactionBlock(
  config: SuiConfig,
  txBytes: String,
  options: ExecuteTransactionBlockResponseOptions,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<DryRunTransactionBlockQuery.Data?, SuiError> {

  val transactionInput = mapOf("bcs" to mapOf("value" to txBytes))

  return handleQuery {
      runtime.client(config)
        .query(
          DryRunTransactionBlockQuery(
            transaction = transactionInput,
            showObjectChanges = Optional.presentIfNotNull(options.showObjectChanges),
            showEffects = Optional.presentIfNotNull(options.showEffects),
            showEvents = Optional.presentIfNotNull(options.showEvents),
            showBalanceChanges = Optional.presentIfNotNull(options.showBalanceChanges),
          )
        )
    }
    .toResult()
}

internal suspend fun executeTransactionBlock(
  config: SuiConfig,
  txBytes: String,
  signatures: List<String>,
  options: ExecuteTransactionBlockResponseOptions,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<ExecuteTransactionBlockMutation.Data?, SuiError> =
  handleQuery {
      runtime.client(config)
        .mutation(
          ExecuteTransactionBlockMutation(
            txBytes,
            signatures,
            showBalanceChanges = Optional.presentIfNotNull(options.showBalanceChanges),
            showEffects = Optional.presentIfNotNull(options.showEffects),
            showEvents = Optional.presentIfNotNull(options.showEvents),
            showInput = Optional.presentIfNotNull(options.showInput),
            showObjectChanges = Optional.presentIfNotNull(options.showObjectChanges),
          )
        )
    }
    .toResult()

internal suspend fun getTransactionBlock(
  config: SuiConfig,
  digest: String,
  options: TransactionBlockResponseOptions,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<GetTransactionBlockQuery.Data?, SuiError> =
  handleQuery {
      runtime.client(config)
        .query(
          GetTransactionBlockQuery(
            digest,
            showBalanceChanges = Optional.presentIfNotNull(options.showBalanceChanges),
            showEffects = Optional.presentIfNotNull(options.showEffects),
            showRawEffects = Optional.presentIfNotNull(options.showRawEffects),
            showEvents = Optional.presentIfNotNull(options.showEvents),
            showInput = Optional.presentIfNotNull(options.showInput),
            showObjectChanges = Optional.presentIfNotNull(options.showObjectChanges),
            showRawInput = Optional.presentIfNotNull(options.showRawInput),
          )
        )
    }
    .toResult()

internal suspend fun getTotalTransactionBlocks(
  config: SuiConfig,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<GetTotalTransactionBlocksQuery.Data?, SuiError> =
  handleQuery { runtime.client(config).query(GetTotalTransactionBlocksQuery()) }.toResult()

internal suspend fun queryTransactionBlocks(
  config: SuiConfig,
  filter: TransactionBlockFilter?,
  options: TransactionBlockResponseOptions?,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<QueryTransactionBlocksQuery.Data?, SuiError> =
  handleQuery {
      runtime.client(config)
        .query(
          QueryTransactionBlocksQuery(
            first = Optional.presentIfNotNull(options?.first),
            last = Optional.presentIfNotNull(options?.last),
            before = Optional.presentIfNotNull(options?.before),
            after = Optional.presentIfNotNull(options?.after),
            showBalanceChanges = Optional.presentIfNotNull(options?.showBalanceChanges),
            showEffects = Optional.presentIfNotNull(options?.showEffects),
            showRawEffects = Optional.presentIfNotNull(options?.showRawEffects),
            showEvents = Optional.presentIfNotNull(options?.showEvents),
            showInput = Optional.presentIfNotNull(options?.showInput),
            showObjectChanges = Optional.presentIfNotNull(options?.showObjectChanges),
            showRawInput = Optional.presentIfNotNull(options?.showRawInput),
            filter = Optional.presentIfNotNull(filter?.toGenerated()),
          )
        )
    }
    .toResult()

internal suspend fun paginateTransactionBlockLists(
  config: SuiConfig,
  digest: String,
  hasMoreEvents: Boolean,
  hasMoreBalanceChanges: Boolean,
  hasMoreObjectChanges: Boolean,
  afterEvents: String?,
  afterBalanceChanges: String?,
  afterObjectChanges: String?,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<PaginateTransactionBlockListsQuery.Data?, SuiError> =
  handleQuery {
      runtime.client(config)
        .query(
          PaginateTransactionBlockListsQuery(
            digest,
            hasMoreEvents,
            hasMoreBalanceChanges,
            hasMoreObjectChanges,
            afterEvents = Optional.presentIfNotNull(afterEvents),
            afterBalanceChanges = Optional.presentIfNotNull(afterBalanceChanges),
            afterObjectChanges = Optional.presentIfNotNull(afterObjectChanges),
          )
        )
    }
    .toResult()

internal suspend fun signTransaction(message: ByteArray, signer: Account): Result<ByteArray, E> {
  return signer.sign(message)
}

@OptIn(ExperimentalEncodingApi::class)
internal suspend fun signAndSubmitTransaction(
  config: SuiConfig,
  signer: Account,
  ptb: ProgrammableTransaction,
  gasBudget: ULong,
  options: ExecuteTransactionBlockResponseOptions,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<ExecuteTransactionBlockMutation.Data?, SuiError> {

  val gasPrice =
    when (val gp = getReferenceGasPrice(config, runtime)) {
      is Result.Ok -> gp.value
      is Result.Err -> throw SuiException("Failed to get gas price")
    }

  val paymentObject =
    when (val po = getCoins(config, signer.address, runtime = runtime)) {
      is Result.Ok -> po.value
      is Result.Err -> throw SuiException("Failed to get payment object")
    }

  val coins =
    paymentObject
      ?.address
      ?.objects
      ?.nodes
      ?.map {
        ObjectReference(
          Reference(AccountAddress.fromString(it.address.toString())),
          it.version.toString().toLong(),
          ObjectDigest(Digest(it.digest.toString())),
        )
      }
      .takeUnless { it.isNullOrEmpty() } ?: throw SuiException("Failed to get payment object")

  val txData =
    TransactionDataComposer.programmable(
      sender = signer.address,
      gasPayment = coins,
      pt = ptb,
      gasBudget = gasBudget,
      gasPrice = gasPrice?.epoch?.referenceGasPrice.toString().toULong(),
    )

  val intentMessage = IntentMessage(Intent.suiTransaction(), txData)

  val serializedSignatureBytes: ByteArray =
    when (val sig = signer.sign(hash(Hash.BLAKE2B256, Bcs.encodeToByteArray(intentMessage)))) {
      is Result.Ok -> {
        when (signer.scheme) {
          SignatureScheme.PASSKEY -> sig.value
          else -> byteArrayOf(signer.scheme.scheme) + sig.value + signer.publicKey.data
        }
      }
      is Result.Err -> {
        throw sig.error
      }
    }

  val tx = txData with listOf(Base64.encode(serializedSignatureBytes))

  val content = tx.content()

  val response =
    runtime.client(config)
      .mutation(
        ExecuteTransactionBlockMutation(
          transactionDataBcs = content.first,
          signatures = content.second,
          showBalanceChanges = Optional.presentIfNotNull(options.showBalanceChanges),
          showEffects = Optional.presentIfNotNull(options.showEffects),
          showEvents = Optional.presentIfNotNull(options.showEvents),
          showInput = Optional.presentIfNotNull(options.showInput),
          showObjectChanges = Optional.presentIfNotNull(options.showObjectChanges),
        )
      )
      .execute()

  if (response.errors != null) {
    throw SuiException(response.errors.toString())
  }

  return Result.Ok(response.data)
}

internal fun sponsoredTransaction(
  ptb: ProgrammableTransaction,
  sender: AccountAddress,
  expiration: TransactionExpiration,
): Result<GasLessTransactionData, Exception> {
  return if (sender == AccountAddress.EMPTY) {
    Result.Err(Exception("Sender address cannot be empty"))
  } else {
    Result.Ok(GasLessTransactionData.new(ptb, sender, expiration))
  }
}

/**
 * Waits for a transaction block to be processed and available on the network by polling the
 * `getTransactionBlock` API.
 *
 * This is a crucial utility to use after `signAndExecuteTransactionBlock` to ensure a transaction's
 * effects are finalized and available for querying before proceeding. This implementation uses
 * idiomatic Kotlin coroutines for robust handling of timeouts, polling, and cancellation.
 *
 * @param digest The digest of the transaction to wait for.
 * @param options The options object specifying which fields to return (e.g., effects, object
 *   changes).
 * @param timeout The total time in milliseconds to wait for the transaction before failing.
 *   Defaults to 60 seconds.
 * @param pollInterval The time in milliseconds to wait between each polling attempt. Defaults to 2
 *   seconds.
 * @return A [Result.Ok] containing the transaction block response once it's found, or a
 *   [Result.Err] if the operation times out or encounters an unrecoverable error.
 */
internal suspend fun waitForTransaction(
  config: SuiConfig,
  digest: String,
  options: TransactionBlockResponseOptions,
  timeout: Long = 10000,
  pollInterval: Long = 2_000L,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
  lookup: suspend (
    SuiConfig,
    String,
    TransactionBlockResponseOptions,
  ) -> Result<GetTransactionBlockQuery.Data?, SuiError> = { lookupConfig, lookupDigest, lookupOptions ->
    getTransactionBlock(lookupConfig, lookupDigest, lookupOptions, runtime)
  },
): Result<GetTransactionBlockQuery.Data?, SuiError> {
  return try {
    withTimeout<Result<GetTransactionBlockQuery.Data?, SuiError>>(timeout) {
      var completed: Result<GetTransactionBlockQuery.Data?, SuiError>? = null
      while (completed == null) {
        when (val result = lookup(config, digest, options)) {
          is Result.Ok -> completed = result
          is Result.Err -> {
            delay(pollInterval)
          }
        }
      }
      completed
    }
  } catch (e: TimeoutCancellationException) {
    Result.Err(
      SuiError(
        errors = listOf(SdkErrorDetail(message = "Timed out waiting for transaction $digest"))
      )
    )
  } catch (e: Exception) {
    Result.Err(
      SuiError(errors = listOf(SdkErrorDetail(message = "Unexpected error: ${e.message}")))
    )
  }
}
