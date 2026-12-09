package xyz.mcxross.ksui.ptb

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import xyz.mcxross.ksui.core.exception.SdkErrorDetail
import xyz.mcxross.ksui.core.exception.SuiError
import xyz.mcxross.ksui.core.model.AccountAddress
import xyz.mcxross.ksui.core.model.ObjectDataOptions
import xyz.mcxross.ksui.core.model.ObjectId
import xyz.mcxross.ksui.core.model.Result
import xyz.mcxross.ksui.core.ptb.Argument
import xyz.mcxross.ksui.core.ptb.Command
import xyz.mcxross.ksui.core.ptb.ProgrammableMoveCall
import xyz.mcxross.ksui.core.ptb.ResolvedObjectOwner
import xyz.mcxross.ksui.generated.GetNormalizedMoveFunctionQuery
import xyz.mcxross.ksui.generated.MultiGetObjectsQuery
import xyz.mcxross.ksui.generated.fragment.RPC_MOVE_FUNCTION_FIELDS
import xyz.mcxross.ksui.generated.fragment.RPC_OBJECT_FIELDS
import xyz.mcxross.ksui.generated.fragment.RPC_OBJECT_OWNER_FIELDS

private class FakeResolutionDataSource : GraphqlResolutionDataSource {
  var signatureResult: Result<GetNormalizedMoveFunctionQuery.Data?, SuiError> = Result.Ok(null)
  var objectResult: Result<MultiGetObjectsQuery.Data?, SuiError> = Result.Ok(null)
  var signatureCalls = 0
  var objectOptions: ObjectDataOptions? = null

  override suspend fun getNormalizedMoveFunction(
    target: String
  ): Result<GetNormalizedMoveFunctionQuery.Data?, SuiError> {
    signatureCalls += 1
    return signatureResult
  }

  override suspend fun multiGetObjects(
    objectIds: List<String>,
    options: ObjectDataOptions,
  ): Result<MultiGetObjectsQuery.Data?, SuiError> {
    objectOptions = options
    return objectResult
  }
}

private fun signature(vararg parameters: Any): GetNormalizedMoveFunctionQuery.Data {
  val fields =
    RPC_MOVE_FUNCTION_FIELDS(
      name = "transfer",
      visibility = null,
      isEntry = true,
      parameters = parameters.map { RPC_MOVE_FUNCTION_FIELDS.Parameter(it) },
      typeParameters = emptyList(),
      `return` = emptyList(),
    )
  return GetNormalizedMoveFunctionQuery.Data(
    GetNormalizedMoveFunctionQuery.Object(
      address = "0x2",
      asMovePackage =
        GetNormalizedMoveFunctionQuery.AsMovePackage(
          GetNormalizedMoveFunctionQuery.Module(
            fileFormatVersion = 6,
            function = GetNormalizedMoveFunctionQuery.Function("MoveFunction", fields),
          )
        ),
    )
  )
}

private fun moveCall(function: String = "transfer"): Command.MoveCall =
  Command.MoveCall(
    ProgrammableMoveCall(
      pakage = ObjectId(AccountAddress.fromString("0x2")),
      module = "coin",
      function = function,
      typeArguments = emptyList(),
      arguments = listOf(Argument.Input(1u), Argument.Input(2u)),
    )
  )

private fun owner(type: String, sharedVersion: String? = null): RPC_OBJECT_FIELDS.Owner {
  val ownerFields =
    RPC_OBJECT_OWNER_FIELDS(
      __typename = type,
      onAddressOwner = null,
      onObjectOwner = null,
      onShared = sharedVersion?.let { RPC_OBJECT_OWNER_FIELDS.OnShared(it) },
      onImmutable = null,
      onConsensusAddressOwner = null,
    )
  return RPC_OBJECT_FIELDS.Owner(type, ownerFields)
}

private fun resolvedObject(id: String, owner: RPC_OBJECT_FIELDS.Owner): MultiGetObjectsQuery.MultiGetObject =
  MultiGetObjectsQuery.MultiGetObject(
    "Object",
    RPC_OBJECT_FIELDS(
      objectId = id,
      version = "9",
      asMoveObject = null,
      owner = owner,
      previousTransaction = null,
      storageRebate = null,
      digest = "11111111111111111111111111111111",
    ),
  )

class GraphqlProgrammableTransactionResolverTest :
  StringSpec({
    "mutable input discovery skips non-calls and caches function signatures" {
      val source = FakeResolutionDataSource()
      source.signatureResult =
        Result.Ok(signature(mapOf("ref" to "&mut"), mapOf("ref" to "&")))
      val resolver = GraphqlProgrammableTransactionResolver(source)

      val indexes =
        resolver.mutableInputIndexes(
          listOf(
            Command.TransferObjects(emptyList(), Argument.Input(0u)),
            moveCall(),
            moveCall(),
          )
        )

      indexes shouldContainExactly setOf(1)
      source.signatureCalls shouldBe 1
    }

    "object resolution maps shared and address owners and normalizes IDs" {
      val source = FakeResolutionDataSource()
      source.objectResult =
        Result.Ok(
          MultiGetObjectsQuery.Data(
            listOf(
              resolvedObject("0x1", owner("Shared", "7")),
              resolvedObject("0x2", owner("AddressOwner")),
              null,
            )
          )
        )
      val resolver = GraphqlProgrammableTransactionResolver(source)

      val objects = resolver.resolveObjects(listOf("0x1", "0x2"))

      objects.keys shouldContainExactly
        setOf(
          "0x${"1".padStart(64, '0')}",
          "0x${"2".padStart(64, '0')}",
        )
      objects.getValue("0x${"1".padStart(64, '0')}").owner shouldBe
        ResolvedObjectOwner.Shared(7)
      objects.getValue("0x${"2".padStart(64, '0')}").owner shouldBe
        ResolvedObjectOwner.AddressOwner
      source.objectOptions shouldBe ObjectDataOptions(showOwner = true)
    }

    "missing object data resolves to an empty map" {
      val resolver = GraphqlProgrammableTransactionResolver(FakeResolutionDataSource())
      resolver.resolveObjects(listOf("0x1")) shouldBe emptyMap()
    }

    "unsupported owners and upstream errors fail with context" {
      val immutable = FakeResolutionDataSource()
      immutable.objectResult =
        Result.Ok(MultiGetObjectsQuery.Data(listOf(resolvedObject("0x1", owner("Immutable")))))
      GraphqlProgrammableTransactionResolver(immutable)
        .resolveObjects(listOf("0x1"))
        .getValue("0x${"1".padStart(64, '0')}")
        .owner shouldBe ResolvedObjectOwner.Immutable

      val unsupported = FakeResolutionDataSource()
      unsupported.objectResult =
        Result.Ok(MultiGetObjectsQuery.Data(listOf(resolvedObject("0x1", owner("ObjectOwner")))))
      shouldThrow<IllegalStateException> {
          GraphqlProgrammableTransactionResolver(unsupported).resolveObjects(listOf("0x1"))
        }
        .message shouldBe "Unsupported object owner type: ObjectOwner"

      val failure = SuiError(listOf(SdkErrorDetail(message = "upstream")))
      val signatureFailure = FakeResolutionDataSource()
      signatureFailure.signatureResult = Result.Err(failure)
      shouldThrow<IllegalStateException> {
          GraphqlProgrammableTransactionResolver(signatureFailure)
            .mutableInputIndexes(listOf(moveCall()))
        }
        .message shouldBe "Failed to get function signature for 0x${"2".padStart(64, '0')}::coin::transfer"

      val objectFailure = FakeResolutionDataSource()
      objectFailure.objectResult = Result.Err(failure)
      shouldThrow<IllegalStateException> {
          GraphqlProgrammableTransactionResolver(objectFailure).resolveObjects(listOf("0x1"))
        }
        .message
        ?.startsWith("Failed to resolve objects:") shouldBe true
    }
  })
