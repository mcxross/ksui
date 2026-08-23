package xyz.mcxross.ksui.grpc.internal

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.rpc.grpc.GrpcStatusCode
import xyz.mcxross.ksui.core.model.Result

class GrpcResultTest :
  StringSpec({
    "handleGrpc returns unary success" {
      handleGrpc { "ok" } shouldBe Result.Ok("ok")
    }

    "handleGrpc converts status failures to structured Sui errors" {
      val result = handleGrpc<String> { throw GrpcStatusCode.NOT_FOUND.asException("missing") }

      result.shouldBeInstanceOf<Result.Err<*>>()
      val detail = (result as Result.Err).error.errors!!.single()
      detail.message shouldBe "missing"
      detail.extensions!!["code"] shouldBe "NOT_FOUND"
      detail.extensions!!["grpcStatus"] shouldBe GrpcStatusCode.NOT_FOUND.value
      detail.extensions!!["exception"] shouldBe "GrpcStatusException"
    }

    "handleGrpc converts generic failures and preserves cancellation" {
      val generic = handleGrpc<String> { throw IllegalStateException("broken") }
      generic.shouldBeInstanceOf<Result.Err<*>>()
      val detail = (generic as Result.Err).error.errors!!.single()
      detail.message shouldBe "gRPC client request failed: broken"
      detail.extensions!!["exception"] shouldBe "Throwable"

      var cancelled = false
      try {
        handleGrpc<String> { throw CancellationException("stop") }
      } catch (_: CancellationException) {
        cancelled = true
      }
      cancelled shouldBe true
    }

    "flow adapter maps values and status or generic errors" {
      flowOf(1, 2).asGrpcResult().toList() shouldBe listOf(Result.Ok(1), Result.Ok(2))

      val status =
        flow<Int> { throw GrpcStatusCode.UNAVAILABLE.asException("offline") }
          .asGrpcResult()
          .toList()
          .single()
      status.shouldBeInstanceOf<Result.Err<*>>()
      (status as Result.Err).error.errors!!.single().extensions!!["code"] shouldBe "UNAVAILABLE"

      val generic = flow<Int> { error("stream failed") }.asGrpcResult().toList().single()
      generic.shouldBeInstanceOf<Result.Err<*>>()
      (generic as Result.Err).error.errors!!.single().message shouldBe
        "gRPC client request failed: stream failed"
    }

    "flow adapter rethrows cancellation and non-Exception throwables" {
      var cancelled = false
      try {
        flow<Int> { throw CancellationException("stop") }.asGrpcResult().toList()
      } catch (_: CancellationException) {
        cancelled = true
      }
      cancelled shouldBe true

      var fatal = false
      try {
        flow<Int> { throw AssertionError("fatal") }.asGrpcResult().toList()
      } catch (_: AssertionError) {
        fatal = true
      }
      fatal shouldBe true
    }
  })
