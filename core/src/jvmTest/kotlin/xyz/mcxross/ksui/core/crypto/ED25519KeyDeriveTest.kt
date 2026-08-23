package xyz.mcxross.ksui.core.crypto

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContainExactly

private fun String.hexBytes(): ByteArray =
  chunked(2).map { byte -> byte.toInt(16).toByte() }.toByteArray()

class ED25519KeyDeriveTest :
  StringSpec({
    val seed = "000102030405060708090a0b0c0d0e0f".hexBytes()

    "SLIP-0010 master and hardened child derivation match the published vector" {
      val master = ED25519KeyDerive.createMasterKey(seed)
      master.key.toList() shouldContainExactly
        "2b4be7f19ee27bbf30c667b642d5f4aa69fd169872f8fc3059c08ebae2eb19e7"
          .hexBytes()
          .toList()
      master.chaincode.toList() shouldContainExactly
        "90046a93de5380a72b5e45010748567d5ea02bbf6522f979e05c0d8d8ca9fffb"
          .hexBytes()
          .toList()

      val child = master.deriveFromPath("m/0H/1H")
      child.key.toList() shouldContainExactly
        "b1d0bad404bf35da785a64ca1ac54b2617211d2777696fbffaf208f746ae84f2"
          .hexBytes()
          .toList()
      child.chaincode.toList() shouldContainExactly
        "a320425f77d1b5c2505a6b1b27382b37368ee640e3557c315416801243552f14"
          .hexBytes()
          .toList()
    }

    "ED25519 derivation rejects invalid paths and non-hardened child indexes" {
      val master = ED25519KeyDerive.createMasterKey(seed)

      listOf("", "44H/784H", "m/0", "m//0H", "m/nopeH", "m/2147483648H").forEach { path ->
        shouldThrow<IllegalArgumentException> { master.deriveFromPath(path) }
      }
      shouldThrow<RuntimeException> { master.derive(1) }
    }
  })
