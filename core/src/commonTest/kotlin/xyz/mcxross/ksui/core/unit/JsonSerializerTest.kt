package xyz.mcxross.ksui.core.unit

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import xyz.mcxross.ksui.core.model.AccountAddress
import xyz.mcxross.ksui.core.model.DataTransactionInput
import xyz.mcxross.ksui.core.model.Digest
import xyz.mcxross.ksui.core.model.MoveFunctionArgType
import xyz.mcxross.ksui.core.model.MoveFunctionParameter
import xyz.mcxross.ksui.core.model.ObjectDigest
import xyz.mcxross.ksui.core.model.ObjectId
import xyz.mcxross.ksui.core.model.ObjectReference
import xyz.mcxross.ksui.core.model.Option
import xyz.mcxross.ksui.core.model.Reference
import xyz.mcxross.ksui.core.model.TransactionFilter
import xyz.mcxross.ksui.core.ptb.ProgrammableTransaction
import xyz.mcxross.ksui.core.ptb.TransactionKind
import xyz.mcxross.ksui.core.serializer.MoveFunctionArgTypeSerializer
import xyz.mcxross.ksui.core.serializer.MoveNormalizedFunctionParameterSerializer
import xyz.mcxross.ksui.core.serializer.OptionSerializer
import xyz.mcxross.ksui.core.serializer.TransactionFilterSerializer
import xyz.mcxross.ksui.core.serializer.TransactionInputListSerializer
import xyz.mcxross.ksui.core.serializer.TransactionListSerializer

@Serializable private data class StatusPayload(val status: String, val value: Int)

private fun reference(): ObjectReference =
  ObjectReference(
    Reference(AccountAddress.fromString("0x1")),
    7,
    ObjectDigest(Digest("BqrFumAb7yjZKKQUApKjzqdgHUZY3XaTNWxNQsvjMSBc")),
  )

class JsonSerializerTest :
  StringSpec({
    "transaction inputs round-trip every supported variant" {
      val inputs =
        listOf(
          DataTransactionInput.DtiImmOrOwnedObject(
            type = "object",
            objectType = "immOrOwnedObject",
            objectId = "0x1",
            version = 8,
            digest = "digest",
          ),
          DataTransactionInput.DtiSharedObject(
            type = "object",
            objectType = "sharedObject",
            objectId = "0x2",
            initialSharedVersion = 3,
            mutable = true,
          ),
          DataTransactionInput.DtiPure("pure", "u64", "42"),
          DataTransactionInput.DtiDefault("default"),
        )

      val encoded = Json.encodeToString(TransactionInputListSerializer, inputs)
      val decoded = Json.decodeFromString(TransactionInputListSerializer, encoded)

      decoded shouldBe inputs
    }

    "transaction input decoder defaults unknown types and rejects malformed required fields" {
      Json.decodeFromString(TransactionInputListSerializer, """[{"type":"mystery"}]""") shouldBe
        listOf(DataTransactionInput.DtiDefault("default"))
      shouldThrow<NullPointerException> {
        Json.decodeFromString(
          TransactionInputListSerializer,
          """[{"type":"object","objectType":"immOrOwnedObject","version":1,"digest":"d"}]""",
        )
      }
      shouldThrow<NumberFormatException> {
        Json.decodeFromString(
          TransactionInputListSerializer,
          """[{"type":"object","objectType":"sharedObject","objectId":"0x1","initialSharedVersion":"bad","mutable":true}]""",
        )
      }
    }

    "transaction input serializer safely defaults unknown subclasses" {
      val unknown =
        object : DataTransactionInput() {
          override val type: String = "custom"
        }
      Json.encodeToString(TransactionInputListSerializer, listOf(unknown)) shouldBe
        "[{\"type\":\"default\"}]"
    }

    "Move function parameter decoder covers primitive, struct, vector, and fallback shapes" {
      val cases =
        mapOf(
          "\"Address\"" to "Address",
          "\"U64\"" to "U64",
          "\"Other\"" to "Undefined",
          "7" to "Undefined",
          "{}" to "Undefined",
          "{\"MutableReference\":{}}" to "MutableReference",
          "{\"Vector\":{\"U8\":{}}}" to "U8",
          "{\"Vector\":{\"U64\":{}}}" to "U64",
          "{\"Vector\":{\"U128\":{}}}" to "U128",
          "{\"Vector\":{\"U256\":{}}}" to "U256",
          "{\"Vector\":{\"Bool\":{}}}" to "Undefined",
          "{\"Vector\":\"U8\"}" to "Undefined",
          "[]" to "Undefined",
        )

      cases.forEach { (json, expected) ->
        val decoded = Json.decodeFromString(MoveNormalizedFunctionParameterSerializer, json)
        val actual =
          if (decoded is MoveFunctionParameter.Vector) decoded.of.toString() else decoded.toString()
        actual shouldBe expected
      }

      Json.decodeFromString(
        MoveNormalizedFunctionParameterSerializer,
        """{"Struct":{"address":"0x2","module":"coin","name":"Coin"}}""",
      ) shouldBe MoveFunctionParameter.Struct("0x2", "coin", "Coin")
    }

    "Move argument type decoder covers objects, strings, defaults, and arrays" {
      Json.decodeFromString(MoveFunctionArgTypeSerializer, """{"Object":"ByValue"}""") shouldBe
        MoveFunctionArgType.MoveFunctionArgObject("ByValue")
      Json.decodeFromString(MoveFunctionArgTypeSerializer, "\"Pure\"") shouldBe
        MoveFunctionArgType.MoveFunctionArgString("Pure")
      Json.decodeFromString(MoveFunctionArgTypeSerializer, "12") shouldBe
        MoveFunctionArgType.MoveFunctionArgDefault("ksui-default")
      Json.decodeFromString(MoveFunctionArgTypeSerializer, "[]") shouldBe
        MoveFunctionArgType.MoveFunctionArgDefault("ksui-default")
      Json.decodeFromString(MoveFunctionArgTypeSerializer, "{}") shouldBe
        MoveFunctionArgType.MoveFunctionArgObject("ksui-default")
    }

    "transaction list decoder handles MoveCall, SplitCoins, missing fields, and defaults" {
      val decoded =
        Json.decodeFromString(
          TransactionListSerializer,
          """
          [
                      {"MoveCall":{"package":"0x2","module":"coin","function":"transfer","type_arguments":["u64"]}},
                      {"MoveCall":{}},
                      {"SplitCoins":[]},
                      {"Unknown":true}
                    ]
          """
            .trimIndent(),
        )

      decoded[0] shouldBe TransactionKind.MoveCall("0x2", "coin", "transfer", listOf("u64"))
      decoded[1] shouldBe
        TransactionKind.MoveCall("ksui-default", "ksui-default", "ksui-default", null)
      decoded[2] shouldBe TransactionKind.SplitCoin(emptyList())
      decoded[3] shouldBe TransactionKind.DefaultTransaction("default")
    }

    "transaction list serializer visits every transaction kind" {
      val kinds =
        listOf(
          TransactionKind.MoveCall("0x2", "m", "f"),
          TransactionKind.Publish(emptyMap<String, String>()),
          TransactionKind.PaySui(emptyList(), emptyList(), emptyList()),
          TransactionKind.PayAllSui("0x1", emptyList()),
          TransactionKind.Transfer("0x1", reference()),
          TransactionKind.TransferSui("0x1", 1),
          TransactionKind.SplitCoin(emptyList()),
          TransactionKind.DefaultTransaction("default"),
          TransactionKind.ProgrammableTransaction(
            ProgrammableTransaction(emptyList(), emptyList()),
          ),
        )

      Json.encodeToString(TransactionListSerializer, kinds) shouldBe "[{},{},{},{},{},{},{},{},{}]"
    }

    "transaction filter serializer covers supported and rejected filters" {
      val first = AccountAddress.fromString("0x1")
      val second = AccountAddress.fromString("0x2")
      val id = ObjectId(first)
      listOf(
          TransactionFilter.Checkpoint(10),
          TransactionFilter.MoveFunction(id, "coin", "transfer"),
          TransactionFilter.FromAddress(first),
          TransactionFilter.ToAddress(second),
          TransactionFilter.FromAndToAddress(first, second),
          TransactionFilter.FromOrToAddress(first),
        )
        .forEach { Json.encodeToString(TransactionFilterSerializer, it).isNotEmpty() shouldBe true }

      shouldThrow<Exception> {
        Json.encodeToString(TransactionFilterSerializer, TransactionFilter.InputObject(id))
      }
      shouldThrow<Exception> {
        Json.encodeToString(TransactionFilterSerializer, TransactionFilter.ChangedObject(id))
      }
      shouldThrow<NotImplementedError> {
        Json.decodeFromString(TransactionFilterSerializer, "{}")
      }
    }

    "option serializer maps found values and absent statuses" {
      val serializer = OptionSerializer(StatusPayload.serializer())
      val payload = StatusPayload("VersionFound", 7)

      Json.encodeToString(serializer, Option.Some(payload)) shouldBe
        "{\"status\":\"VersionFound\",\"value\":7}"
      Json.encodeToString(serializer, Option.None) shouldBe "{\"status\":\"ObjectNotFound\"}"
      Json.decodeFromString(serializer, """{"status":"VersionFound","value":7}""") shouldBe
        Option.Some(payload)
      Json.decodeFromString(serializer, """{"status":"VersionNotFound","value":7}""") shouldBe
        Option.None
      Json.decodeFromString(serializer, "7") shouldBe Option.None
    }
  })
