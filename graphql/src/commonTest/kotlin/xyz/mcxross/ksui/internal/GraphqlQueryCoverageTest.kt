package xyz.mcxross.ksui.internal

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Operation
import com.apollographql.apollo.api.Optional
import com.apollographql.apollo.testing.QueueTestNetworkTransport
import com.apollographql.apollo.testing.enqueueTestResponse
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import xyz.mcxross.ksui.client.GraphqlClientProvider
import xyz.mcxross.ksui.client.GraphqlRuntime
import xyz.mcxross.ksui.core.model.AccountAddress
import xyz.mcxross.ksui.core.model.ObjectDataOptions
import xyz.mcxross.ksui.core.model.Result
import xyz.mcxross.ksui.core.model.SuiConfig
import xyz.mcxross.ksui.generated.GetAllBalancesQuery
import xyz.mcxross.ksui.generated.GetBalanceQuery
import xyz.mcxross.ksui.generated.GetCheckpointQuery
import xyz.mcxross.ksui.generated.GetCoinMetadataQuery
import xyz.mcxross.ksui.generated.GetCoinsQuery
import xyz.mcxross.ksui.generated.GetCurrentEpochQuery
import xyz.mcxross.ksui.generated.GetLatestCheckpointSequenceNumberQuery
import xyz.mcxross.ksui.generated.GetLatestSuiSystemStateQuery
import xyz.mcxross.ksui.generated.GetMoveFunctionArgTypesQuery
import xyz.mcxross.ksui.generated.GetOwnedObjectsQuery
import xyz.mcxross.ksui.generated.GetNormalizedMoveFunctionQuery
import xyz.mcxross.ksui.generated.GetNormalizedMoveModuleQuery
import xyz.mcxross.ksui.generated.GetNormalizedMoveModulesByPackageQuery
import xyz.mcxross.ksui.generated.GetNormalizedMoveStructQuery
import xyz.mcxross.ksui.generated.GetProtocolConfigQuery
import xyz.mcxross.ksui.generated.GetReferenceGasPriceQuery
import xyz.mcxross.ksui.generated.GetTotalSupplyQuery
import xyz.mcxross.ksui.generated.GetTypeLayoutQuery
import xyz.mcxross.ksui.generated.MultiGetObjectsQuery
import xyz.mcxross.ksui.generated.PaginateCheckpointTransactionBlocksQuery
import xyz.mcxross.ksui.generated.PaginateEpochValidatorsQuery
import xyz.mcxross.ksui.generated.PaginateMoveModuleListsQuery
import xyz.mcxross.ksui.generated.type.ObjectKey

private class QueuedGraphqlRuntime {
  private val client = ApolloClient.Builder().networkTransport(QueueTestNetworkTransport()).build()
  val runtime = GraphqlRuntime(GraphqlClientProvider { client })

  fun <D : Operation.Data> enqueue(operation: Operation<D>, data: D) {
    client.enqueueTestResponse(operation, data)
  }
}

class GraphqlQueryCoverageTest :
  StringSpec({
    "coin operations map addresses, types, limits, and cursors" {
      val queued = QueuedGraphqlRuntime()
      val config = SuiConfig()
      val owner = AccountAddress.fromString("0x1")

      val balances = GetAllBalancesQuery.Data(null)
      queued.enqueue(
        GetAllBalancesQuery(owner.toString(), Optional.Present(10), Optional.Present("balance")),
        balances,
      )
      getAllBalances(config, owner, 10, "balance", queued.runtime) shouldBe Result.Ok(balances)

      val coins = GetCoinsQuery.Data(null)
      queued.enqueue(
        GetCoinsQuery(
          owner.toString(),
          Optional.Present(5),
          Optional.Present("coin"),
          Optional.Present("0x2::sui::SUI"),
        ),
        coins,
      )
      getCoins(config, owner, 5, "coin", "0x2::sui::SUI", queued.runtime) shouldBe
        Result.Ok(coins)

      val supply = GetTotalSupplyQuery.Data(null)
      queued.enqueue(GetTotalSupplyQuery("0x2::sui::SUI"), supply)
      getTotalSupply(config, "0x2::sui::SUI", queued.runtime) shouldBe Result.Ok(supply)

      val balance = GetBalanceQuery.Data(null)
      queued.enqueue(
        GetBalanceQuery(owner.toString(), Optional.Present("0x2::sui::SUI")),
        balance,
      )
      getBalance(config, owner, "0x2::sui::SUI", queued.runtime) shouldBe Result.Ok(balance)

      val metadata = GetCoinMetadataQuery.Data(null)
      queued.enqueue(GetCoinMetadataQuery("0x2::sui::SUI"), metadata)
      getCoinMetadata(config, "0x2::sui::SUI", queued.runtime) shouldBe Result.Ok(metadata)
    }

    "general operations execute deterministic responses and pagination options" {
      val queued = QueuedGraphqlRuntime()
      val config = SuiConfig()

      val gas = GetReferenceGasPriceQuery.Data(null)
      queued.enqueue(GetReferenceGasPriceQuery(), gas)
      getReferenceGasPrice(config, queued.runtime) shouldBe Result.Ok(gas)

      val epoch = GetCurrentEpochQuery.Data(null)
      queued.enqueue(GetCurrentEpochQuery(), epoch)
      getCurrentEpoch(config, queued.runtime) shouldBe Result.Ok(epoch)

      val latest = GetLatestCheckpointSequenceNumberQuery.Data(null)
      queued.enqueue(GetLatestCheckpointSequenceNumberQuery(), latest)
      getLatestCheckpointSequenceNumber(config, queued.runtime) shouldBe Result.Ok(latest)

      val checkpoint = GetCheckpointQuery.Data(null)
      queued.enqueue(GetCheckpointQuery(Optional.Absent), checkpoint)
      getCheckpoint(config, null, queued.runtime) shouldBe Result.Ok(checkpoint)

      val state = GetLatestSuiSystemStateQuery.Data(null)
      queued.enqueue(GetLatestSuiSystemStateQuery(), state)
      getLatestSuiSystemState(config, queued.runtime) shouldBe Result.Ok(state)

      val protocol = GetProtocolConfigQuery.Data(null)
      queued.enqueue(GetProtocolConfigQuery(Optional.Present(7)), protocol)
      getProtocolConfig(config, 7, queued.runtime) shouldBe Result.Ok(protocol)

      val transactions = PaginateCheckpointTransactionBlocksQuery.Data(null)
      queued.enqueue(
        PaginateCheckpointTransactionBlocksQuery(Optional.Absent, Optional.Present("next")),
        transactions,
      )
      paginateCheckpointTransactionBlocks(config, null, "next", queued.runtime) shouldBe
        Result.Ok(transactions)

      val validators = PaginateEpochValidatorsQuery.Data(null)
      queued.enqueue(PaginateEpochValidatorsQuery(9L, Optional.Present("validator")), validators)
      paginateEpochValidators(config, 9, "validator", queued.runtime) shouldBe Result.Ok(validators)
    }

    "Move operations map identifiers and module pagination" {
      val queued = QueuedGraphqlRuntime()
      val config = SuiConfig()

      val args = GetMoveFunctionArgTypesQuery.Data(null)
      queued.enqueue(GetMoveFunctionArgTypesQuery("0x2", "coin", "transfer"), args)
      getMoveFunctionArgTypes(config, "0x2", "coin", "transfer", queued.runtime) shouldBe
        Result.Ok(args)

      val function = GetNormalizedMoveFunctionQuery.Data(null)
      queued.enqueue(GetNormalizedMoveFunctionQuery("0x2", "coin", "transfer"), function)
      getNormalizedMoveFunction(config, "0x2", "coin", "transfer", queued.runtime) shouldBe
        Result.Ok(function)

      val module = GetNormalizedMoveModuleQuery.Data(null)
      queued.enqueue(GetNormalizedMoveModuleQuery("0x2", "coin"), module)
      getNormalizedMoveModule(config, "0x2", "coin", queued.runtime) shouldBe Result.Ok(module)

      val modules = GetNormalizedMoveModulesByPackageQuery.Data(null)
      queued.enqueue(
        GetNormalizedMoveModulesByPackageQuery("0x2", Optional.Present("module")),
        modules,
      )
      getNormalizedMoveModulesByPackage(config, "0x2", "module", queued.runtime) shouldBe
        Result.Ok(modules)

      val struct = GetNormalizedMoveStructQuery.Data(null)
      queued.enqueue(GetNormalizedMoveStructQuery("0x2", "coin", "Coin"), struct)
      getNormalizedMoveStruct(config, "0x2", "coin", "Coin", queued.runtime) shouldBe
        Result.Ok(struct)

      val layout = GetTypeLayoutQuery.Data(null)
      queued.enqueue(GetTypeLayoutQuery("0x2::coin::Coin<0x2::sui::SUI>"), layout)
      getTypeLayout(config, "0x2::coin::Coin<0x2::sui::SUI>", queued.runtime) shouldBe
        Result.Ok(layout)

      val pages = PaginateMoveModuleListsQuery.Data(null)
      queued.enqueue(
        PaginateMoveModuleListsQuery(
          packageId = "0x2",
          module = "coin",
          hasMoreFriends = true,
          hasMoreStructs = false,
          hasMoreFunctions = true,
          hasMoreEnums = false,
          afterFriends = Optional.Present("friends"),
          afterStructs = Optional.Present("structs"),
          afterFunctions = Optional.Present("functions"),
          afterEnums = Optional.Present("enums"),
        ),
        pages,
      )
      paginateMoveModuleLists(
        config,
        "0x2",
        "coin",
        true,
        false,
        true,
        false,
        "friends",
        "structs",
        "functions",
        "enums",
        queued.runtime,
      ) shouldBe Result.Ok(pages)
    }

    "object list operations map independent response options" {
      val queued = QueuedGraphqlRuntime()
      val config = SuiConfig()
      val owner = AccountAddress.fromString("0x1")
      val options =
        ObjectDataOptions(
          showBcs = true,
          showContent = false,
          showDisplay = true,
          showType = false,
          showOwner = true,
          showPreviousTransaction = false,
          showStorageRebate = true,
        )

      val owned = GetOwnedObjectsQuery.Data(null)
      queued.enqueue(
        GetOwnedObjectsQuery(
          owner = owner.toString(),
          limit = Optional.Present(12),
          cursor = Optional.Present("owned"),
          showBcs = Optional.Present(true),
          showContent = Optional.Present(false),
          showDisplay = Optional.Present(true),
          showType = Optional.Present(false),
          showOwner = Optional.Present(true),
          showPreviousTransaction = Optional.Present(false),
          showStorageRebate = Optional.Present(true),
        ),
        owned,
      )
      getOwnedObjects(config, owner, 12, "owned", options, queued.runtime) shouldBe Result.Ok(owned)

      val multiple = MultiGetObjectsQuery.Data(emptyList())
      queued.enqueue(
        MultiGetObjectsQuery(
          keys = listOf(ObjectKey("0x1"), ObjectKey("0x2")),
          showBcs = Optional.Present(true),
          showContent = Optional.Present(false),
          showDisplay = Optional.Present(true),
          showType = Optional.Present(false),
          showOwner = Optional.Present(true),
          showPreviousTransaction = Optional.Present(false),
          showStorageRebate = Optional.Present(true),
        ),
        multiple,
      )
      multiGetObjects(config, listOf("0x1", "0x2"), null, null, options, queued.runtime) shouldBe
        Result.Ok(multiple)
    }
  })
