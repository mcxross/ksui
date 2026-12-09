package xyz.mcxross.ksui.internal

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Error
import com.apollographql.apollo.api.Optional
import com.apollographql.apollo.testing.MapTestNetworkTransport
import com.apollographql.apollo.testing.QueueTestNetworkTransport
import com.apollographql.apollo.testing.enqueueTestNetworkError
import com.apollographql.apollo.testing.enqueueTestResponse
import com.apollographql.apollo.testing.registerTestResponse
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import xyz.mcxross.ksui.client.GraphqlClientProvider
import xyz.mcxross.ksui.client.GraphqlRuntime
import xyz.mcxross.ksui.core.model.ExecuteTransactionBlockResponseOptions
import xyz.mcxross.ksui.core.model.ObjectDataOptions
import xyz.mcxross.ksui.core.model.Result
import xyz.mcxross.ksui.core.model.SuiConfig
import xyz.mcxross.ksui.core.model.TransactionBlockResponseOptions
import xyz.mcxross.ksui.generated.DryRunTransactionBlockQuery
import xyz.mcxross.ksui.generated.GetChainIdentifierQuery
import xyz.mcxross.ksui.generated.GetCheckpointsQuery
import xyz.mcxross.ksui.generated.GetObjectQuery
import xyz.mcxross.ksui.generated.GetTransactionBlockQuery
import xyz.mcxross.ksui.generated.PaginateTransactionBlockListsQuery
import xyz.mcxross.ksui.generated.QueryTransactionBlocksQuery

private fun runtime(client: ApolloClient): GraphqlRuntime =
  GraphqlRuntime(GraphqlClientProvider { client })

private fun mapClient(): ApolloClient =
  ApolloClient.Builder().networkTransport(MapTestNetworkTransport()).build()

class GraphqlOperationTest :
  StringSpec({
    "handleQuery returns data, GraphQL errors, empty responses, and network failures" {
      val operation = GetChainIdentifierQuery()
      val successClient =
        ApolloClient.Builder().networkTransport(QueueTestNetworkTransport()).build()
      successClient.enqueueTestResponse(operation, GetChainIdentifierQuery.Data("testnet"))

      val success = getChainIdentifier(SuiConfig(), runtime(successClient))
      success shouldBe Result.Ok(GetChainIdentifierQuery.Data("testnet"))

      val errorClient = ApolloClient.Builder().networkTransport(QueueTestNetworkTransport()).build()
      errorClient.enqueueTestResponse(
        operation = operation,
        data = null,
        errors = listOf(Error.Builder("query failed").putExtension("code", "TEST").build()),
      )
      val graphQlError = getChainIdentifier(SuiConfig(), runtime(errorClient))
      graphQlError.shouldBeInstanceOf<Result.Err<*>>()
      (graphQlError as Result.Err).error.errors!!.single().message shouldBe "query failed"

      val emptyClient = ApolloClient.Builder().networkTransport(QueueTestNetworkTransport()).build()
      emptyClient.enqueueTestResponse(operation = operation, data = null, errors = null)
      val empty = getChainIdentifier(SuiConfig(), runtime(emptyClient))
      empty.shouldBeInstanceOf<Result.Err<*>>()
      (empty as Result.Err).error.errors!!.single().message shouldBe
        "Unknown error: no data and no errors returned from GraphQL server"

      val failedClient =
        ApolloClient.Builder().networkTransport(QueueTestNetworkTransport()).build()
      failedClient.enqueueTestNetworkError()
      val failed = getChainIdentifier(SuiConfig(), runtime(failedClient))
      failed.shouldBeInstanceOf<Result.Err<*>>()
      (failed as Result.Err)
        .error
        .errors!!
        .single()
        .message
        .startsWith("GraphQL client request failed:") shouldBe true
    }

    "dry run keeps balance and object change variables aligned" {
      val client = mapClient()
      val expected =
        DryRunTransactionBlockQuery(
          transaction = mapOf("bcs" to mapOf("value" to "tx")),
          showBalanceChanges = Optional.Present(true),
          showEffects = Optional.Present(false),
          showEvents = Optional.Present(false),
          showObjectChanges = Optional.Present(false),
        )
      val data =
        DryRunTransactionBlockQuery.Data(DryRunTransactionBlockQuery.SimulateTransaction(null))
      client.registerTestResponse(expected, data)

      dryRunTransactionBlock(
        SuiConfig(),
        "tx",
        ExecuteTransactionBlockResponseOptions(
          showBalanceChanges = true,
          showObjectChanges = false,
        ),
        runtime = runtime(client),
      ) shouldBe Result.Ok(data)
    }

    "transaction lookup maps every response option" {
      val client = mapClient()
      val options =
        TransactionBlockResponseOptions(
          showBalanceChanges = true,
          showEffects = false,
          showRawEffects = true,
          showEvents = false,
          showInput = true,
          showObjectChanges = false,
          showRawInput = true,
        )
      val expected =
        GetTransactionBlockQuery(
          digest = "digest",
          showBalanceChanges = Optional.Present(true),
          showEffects = Optional.Present(false),
          showRawEffects = Optional.Present(true),
          showEvents = Optional.Present(false),
          showInput = Optional.Present(true),
          showObjectChanges = Optional.Present(false),
          showRawInput = Optional.Present(true),
        )
      val data = GetTransactionBlockQuery.Data(null)
      client.registerTestResponse(expected, data)

      getTransactionBlock(SuiConfig(), "digest", options, runtime(client)) shouldBe Result.Ok(data)
    }

    "transaction filtering maps pagination and response options" {
      val client = mapClient()
      val options =
        TransactionBlockResponseOptions(
          first = 10,
          last = 3,
          before = "before",
          after = "after",
          showEffects = true,
          showEvents = false,
        )
      val expected =
        QueryTransactionBlocksQuery(
          first = Optional.Present(10),
          last = Optional.Present(3),
          before = Optional.Present("before"),
          after = Optional.Present("after"),
          showEffects = Optional.Present(true),
          showEvents = Optional.Present(false),
        )
      val data = QueryTransactionBlocksQuery.Data(null)
      client.registerTestResponse(expected, data)

      queryTransactionBlocks(SuiConfig(), null, options, runtime(client)) shouldBe Result.Ok(data)
    }

    "transaction list pagination maps all cursors" {
      val client = mapClient()
      val expected =
        PaginateTransactionBlockListsQuery(
          digest = "digest",
          hasMoreEvents = true,
          hasMoreBalanceChanges = false,
          hasMoreObjectChanges = true,
          afterEvents = Optional.Present("events"),
          afterBalanceChanges = Optional.Present("balances"),
          afterObjectChanges = Optional.Present("objects"),
        )
      val data = PaginateTransactionBlockListsQuery.Data(null)
      client.registerTestResponse(expected, data)

      paginateTransactionBlockLists(
        SuiConfig(),
        "digest",
        true,
        false,
        true,
        "events",
        "balances",
        "objects",
        runtime(client),
      ) shouldBe Result.Ok(data)
    }

    "object lookup maps previous transaction independently from owner" {
      val client = mapClient()
      val expected =
        GetObjectQuery(
          id = "0x1",
          showBcs = Optional.Present(false),
          showOwner = Optional.Present(false),
          showPreviousTransaction = Optional.Present(true),
          showContent = Optional.Present(false),
          showDisplay = Optional.Present(false),
          showType = Optional.Present(true),
          showStorageRebate = Optional.Present(false),
        )
      val data = GetObjectQuery.Data(null)
      client.registerTestResponse(expected, data)

      getObject(
        SuiConfig(),
        "0x1",
        ObjectDataOptions(showPreviousTransaction = true, showType = true),
        runtime(client),
      ) shouldBe Result.Ok(data)
    }

    "checkpoint pagination maps optional bounds" {
      val client = mapClient()
      val expected =
        GetCheckpointsQuery(
          first = Optional.Present(20),
          before = Optional.Present("before"),
          last = Optional.Present(5),
          after = Optional.Present("after"),
        )
      val data = GetCheckpointsQuery.Data(null)
      client.registerTestResponse(expected, data)

      getCheckpoints(SuiConfig(), 20, "before", 5, "after", runtime(client)) shouldBe
        Result.Ok(data)
    }
  })
