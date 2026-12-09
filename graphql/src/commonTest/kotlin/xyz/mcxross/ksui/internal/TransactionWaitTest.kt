package xyz.mcxross.ksui.internal

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import xyz.mcxross.ksui.core.exception.SdkErrorDetail
import xyz.mcxross.ksui.core.exception.SuiError
import xyz.mcxross.ksui.core.model.Result
import xyz.mcxross.ksui.core.model.SuiConfig
import xyz.mcxross.ksui.core.model.TransactionBlockResponseOptions
import xyz.mcxross.ksui.generated.GetTransactionBlockQuery
import xyz.mcxross.ksui.generated.fragment.RPC_TRANSACTION_FIELDS

private val pending = Result.Err(SuiError(listOf(SdkErrorDetail(message = "not indexed"))))

class TransactionWaitTest :
  StringSpec({
    "waitForTransaction retries with virtual time and returns the first success" {
      runTest {
        var attempts = 0
        val data =
          GetTransactionBlockQuery.Data(
            GetTransactionBlockQuery.Transaction(
              "Transaction",
              RPC_TRANSACTION_FIELDS("digest", null, null, emptyList(), null),
            ),
          )

        val result =
          waitForTransaction(
            config = SuiConfig(),
            digest = "digest",
            options = TransactionBlockResponseOptions(),
            timeout = 5_000,
            pollInterval = 250,
            lookup = { _, _, _ ->
              attempts += 1
              when (attempts) {
                1 -> pending
                2 -> Result.Ok(GetTransactionBlockQuery.Data(null))
                else -> Result.Ok(data)
              }
            },
          )

        result shouldBe Result.Ok(data)
        attempts shouldBe 3
        currentTime shouldBe 500
      }
    }

    "waitForTransaction reports a deterministic timeout" {
      runTest {
        val result =
          waitForTransaction(
            config = SuiConfig(),
            digest = "missing",
            options = TransactionBlockResponseOptions(),
            timeout = 1_000,
            pollInterval = 100,
            lookup = { _, _, _ -> pending },
          )

        result.shouldBeInstanceOf<Result.Err<*>>()
        (result as Result.Err).error.errors!!.single().message shouldBe
          "Timed out waiting for transaction missing"
        currentTime shouldBe 1_000
      }
    }

    "waitForTransaction converts unexpected lookup failures" {
      runTest {
        val result =
          waitForTransaction(
            config = SuiConfig(),
            digest = "digest",
            options = TransactionBlockResponseOptions(),
            lookup = { _, _, _ -> error("lookup exploded") },
          )

        result.shouldBeInstanceOf<Result.Err<*>>()
        (result as Result.Err).error.errors!!.single().message shouldBe
          "Unexpected error: lookup exploded"
      }
    }
  })
