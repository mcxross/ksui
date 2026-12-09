package xyz.mcxross.ksui.core.unit

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import xyz.mcxross.ksui.core.model.AccountAddress
import xyz.mcxross.ksui.core.model.CallArg
import xyz.mcxross.ksui.core.model.StructTag
import xyz.mcxross.ksui.core.model.TypeTag
import xyz.mcxross.ksui.core.ptb.Argument
import xyz.mcxross.ksui.core.ptb.Command
import xyz.mcxross.ksui.core.ptb.ProgrammableTransactionBuilder
import xyz.mcxross.ksui.core.ptb.arg
import xyz.mcxross.ksui.core.ptb.generic
import xyz.mcxross.ksui.core.ptb.isPure

private fun struct(module: String, name: String): TypeTag.Struct =
  TypeTag.Struct(
    StructTag(AccountAddress.fromString(if (module == "object") "0x2" else "0x1"), module, name),
  )

@OptIn(ExperimentalUnsignedTypes::class)
class ExtendedPtbTest :
  StringSpec({
    "isPure recognizes scalar, nested vector, and supported struct types" {
      listOf(
          TypeTag.Bool,
          TypeTag.U8,
          TypeTag.U16,
          TypeTag.U32,
          TypeTag.U64,
          TypeTag.U128,
          TypeTag.U256,
          TypeTag.Address,
          TypeTag.Signer,
          TypeTag.Vector(TypeTag.Vector(TypeTag.U8)),
          StructTag.STRING.let(TypeTag::Struct),
          struct("ascii", "String"),
          struct("object", "ID"),
        )
        .forEach { isPure(it) shouldBe true }

      isPure(struct("coin", "Coin")) shouldBe false
      isPure(TypeTag.Vector(struct("coin", "Coin"))) shouldBe false
    }

    "scalar and nested pure arguments encode into transaction inputs" {
      val builder = ProgrammableTransactionBuilder()

      builder.arg(true)
      builder.arg(7.toUByte())
      builder.arg(300.toUShort())
      builder.arg(70_000u)
      builder.arg(9_000_000_000uL)
      builder.arg("hello")
      builder.arg(AccountAddress.fromString("0x123"))
      builder.arg(
        listOf(listOf(1.toUByte(), 2.toUByte()), listOf(3.toUByte())),
        TypeTag.Vector(TypeTag.U8),
      )
      builder.generic(TypeTag.U128, UByteArray(16) { it.toUByte() })
      builder.generic(TypeTag.U256, UByteArray(32) { (it + 1).toUByte() })

      val transaction = builder.build()
      transaction.inputs.size shouldBe 10
      transaction.inputs.forEach { it.shouldBeInstanceOf<CallArg.Pure>() }
      (transaction.inputs[7] as CallArg.Pure).data.first().toInt() shouldBe 2
    }

    "object vectors become object inputs followed by MakeMoveVec" {
      val builder = ProgrammableTransactionBuilder()
      val result =
        builder.arg(
          listOf("0x1", "0x2"),
          struct("coin", "Coin"),
        )

      result shouldBe Argument.Result(0u)
      builder.list.single().shouldBeInstanceOf<Command.MakeMoveVec>()
      val command = builder.list.single() as Command.MakeMoveVec
      command.typeTag shouldBe struct("coin", "Coin")
      command.values shouldBe listOf(Argument.Input(0u), Argument.Input(1u))
    }

    "generic arguments reject malformed values and unsupported pure types" {
      val builder = ProgrammableTransactionBuilder()

      shouldThrow<IllegalArgumentException> { builder.generic(TypeTag.Vector(TypeTag.U8), "no") }
      shouldThrow<IllegalArgumentException> {
        builder.generic(TypeTag.Vector(TypeTag.U8), listOf(1.toUByte(), null))
      }
      shouldThrow<ClassCastException> { builder.generic(TypeTag.U64, "wrong") }
      shouldThrow<IllegalArgumentException> { builder.generic(struct("coin", "Coin"), 7) }
      shouldThrow<IllegalArgumentException> { builder.generic(TypeTag.Signer, "0x1") }
    }

    "StructTag renders generic parameters" {
      StructTag(
          AccountAddress.fromString("0x2"),
          "coin",
          "Coin",
          listOf(TypeTag.U8, TypeTag.Vector(TypeTag.U64)),
        )
        .toString()
        .endsWith("::coin::Coin<u8, vector<u64>>") shouldBe true
    }
  })
