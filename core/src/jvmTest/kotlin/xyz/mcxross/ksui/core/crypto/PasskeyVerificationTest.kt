package xyz.mcxross.ksui.core.crypto

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.math.BigInteger
import java.security.MessageDigest
import java.util.Base64
import org.bouncycastle.asn1.ASN1Integer
import org.bouncycastle.asn1.DERSequence
import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.ec.CustomNamedCurves
import org.bouncycastle.crypto.params.ECDomainParameters
import org.bouncycastle.crypto.params.ECPrivateKeyParameters
import org.bouncycastle.crypto.signers.ECDSASigner
import xyz.mcxross.bcs.Bcs
import xyz.mcxross.ksui.core.model.PasskeyAuthenticator
import xyz.mcxross.ksui.core.model.Result

private data class PasskeyFixture(
  val publicKey: PasskeyPublicKey,
  val message: ByteArray,
  val authenticatorData: ByteArray,
  val clientDataJson: String,
  val userSignature: ByteArray,
  val signature: ByteArray,
)

private fun sha256ForTest(value: ByteArray): ByteArray =
  MessageDigest.getInstance("SHA-256").digest(value)

private fun BigInteger.toFixed32(): ByteArray {
  val unsigned = toByteArray().dropWhile { it == 0.toByte() }.toByteArray()
  return ByteArray(32 - unsigned.size) + unsigned
}

private fun serializedPasskey(
  authenticatorData: ByteArray,
  clientDataJson: String,
  userSignature: ByteArray,
): ByteArray =
  byteArrayOf(SignatureScheme.PASSKEY.scheme) +
    Bcs.encodeToByteArray(
      PasskeyAuthenticator(authenticatorData, clientDataJson, userSignature),
    )

private fun validPasskeyFixture(rpId: String, origin: String): PasskeyFixture {
  val message = ByteArray(32) { it.toByte() }
  val challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(message)
  val clientDataJson = """{"type":"webauthn.get","challenge":"$challenge","origin":"$origin"}"""
  val authenticatorData = sha256ForTest(rpId.toByteArray()) + byteArrayOf(0x05) + ByteArray(4)

  val curve = CustomNamedCurves.getByName("secp256r1")
  val domain = ECDomainParameters(curve.curve, curve.g, curve.n, curve.h)
  val privateKey = BigInteger("7")
  val publicKeyBytes = curve.g.multiply(privateKey).normalize().getEncoded(true)
  val signedBytes = authenticatorData + sha256ForTest(clientDataJson.toByteArray())
  val signer = ECDSASigner().apply { init(true, ECPrivateKeyParameters(privateKey, domain)) }
  val (r, rawS) = signer.generateSignature(sha256ForTest(signedBytes))
  val s = if (rawS > curve.n.shiftRight(1)) curve.n.subtract(rawS) else rawS
  val userSignature =
    byteArrayOf(SignatureScheme.Secp256r1.scheme) + r.toFixed32() + s.toFixed32() + publicKeyBytes

  return PasskeyFixture(
    publicKey = PasskeyPublicKey(publicKeyBytes),
    message = message,
    authenticatorData = authenticatorData,
    clientDataJson = clientDataJson,
    userSignature = userSignature,
    signature = serializedPasskey(authenticatorData, clientDataJson, userSignature),
  )
}

class PasskeyVerificationTest :
  StringSpec({
    val rpId = "signin.example.test"
    val origin = "android:apk-key-hash:test-application"
    val challenge = ByteArray(32) { it.toByte() }
    val challengeBase64 = Base64.getUrlEncoder().withoutPadding().encodeToString(challenge)
    val clientData = """{"type":"webauthn.get","challenge":"$challengeBase64","origin":"$origin"}"""

    fun sha256(bytes: ByteArray): ByteArray =
      SHA256Digest().let {
        it.update(bytes, 0, bytes.size)
        ByteArray(it.digestSize).also { out -> it.doFinal(out, 0) }
      }

    fun authenticatorData(flags: Int, relyingParty: String = rpId): ByteArray =
      MessageDigest.getInstance("SHA-256").digest(relyingParty.toByteArray()) +
        byteArrayOf(flags.toByte()) +
        ByteArray(4)

    "Passkey assertion policy accepts the expected RP, origin, presence, and verification" {
      passkeyAssertionContextIsValid(
        clientDataJson = clientData,
        authenticatorData = authenticatorData(flags = 0x05),
        message = challenge,
        expectedRpId = rpId,
        expectedOrigin = origin,
        requireUserVerification = true,
      ) shouldBe true
    }

    "Passkey assertion policy rejects origin and RP substitution" {
      passkeyAssertionContextIsValid(
        clientDataJson = clientData,
        authenticatorData = authenticatorData(flags = 0x05),
        message = challenge,
        expectedRpId = rpId,
        expectedOrigin = "android:apk-key-hash:attacker",
        requireUserVerification = true,
      ) shouldBe false

      passkeyAssertionContextIsValid(
        clientDataJson = clientData,
        authenticatorData = authenticatorData(flags = 0x05, relyingParty = "attacker.test"),
        message = challenge,
        expectedRpId = rpId,
        expectedOrigin = origin,
        requireUserVerification = true,
      ) shouldBe false
    }

    "Passkey assertion policy rejects missing presence or user verification" {
      passkeyAssertionContextIsValid(
        clientDataJson = clientData,
        authenticatorData = authenticatorData(flags = 0x04),
        message = challenge,
        expectedRpId = rpId,
        expectedOrigin = origin,
        requireUserVerification = true,
      ) shouldBe false

      passkeyAssertionContextIsValid(
        clientDataJson = clientData,
        authenticatorData = authenticatorData(flags = 0x01),
        message = challenge,
        expectedRpId = rpId,
        expectedOrigin = origin,
        requireUserVerification = true,
      ) shouldBe false
    }

    "Bare passkey public keys fail closed without relying-party context" {
      PasskeyPublicKey(ByteArray(33))
        .verify(challenge, byteArrayOf())
        .shouldBeInstanceOf<Result.Err<Exception>>()
    }

    "valid Passkey fixtures verify and malformed components fail closed" {
      val fixture = validPasskeyFixture(rpId, origin)

      fun verify(
        publicKey: PasskeyPublicKey = fixture.publicKey,
        message: ByteArray = fixture.message,
        signature: ByteArray = fixture.signature,
        expectedRpId: String = rpId,
        expectedOrigin: String = origin,
      ): Boolean =
        verifyPasskeyAssertion(
          publicKey,
          message,
          signature,
          expectedRpId,
          expectedOrigin,
        )

      verify() shouldBe true
      verify(signature = fixture.signature.copyOf().apply { this[0] = 0x00 }) shouldBe false
      verify(signature = byteArrayOf(SignatureScheme.PASSKEY.scheme, 0x7f)) shouldBe false
      verify(
        signature = serializedPasskey(fixture.authenticatorData, "not-json", fixture.userSignature),
      ) shouldBe false
      verify(message = fixture.message.copyOf().apply { this[0] = 99 }) shouldBe false
      verify(expectedRpId = "attacker.example") shouldBe false
      verify(expectedOrigin = "https://attacker.example") shouldBe false
      verify(
        signature =
          serializedPasskey(
            fixture.authenticatorData.copyOf().apply { this[32] = 0x00 },
            fixture.clientDataJson,
            fixture.userSignature,
          ),
      ) shouldBe false
      verify(publicKey = PasskeyPublicKey(ByteArray(32))) shouldBe false
      verify(
        signature =
          serializedPasskey(
            fixture.authenticatorData,
            fixture.clientDataJson,
            fixture.userSignature.copyOf(fixture.userSignature.size - 1),
          ),
      ) shouldBe false
      verify(
        signature =
          serializedPasskey(
            fixture.authenticatorData,
            fixture.clientDataJson,
            fixture.userSignature.copyOf().apply { this[0] = SignatureScheme.ED25519.scheme },
          ),
      ) shouldBe false
      verify(
        signature =
          serializedPasskey(
            fixture.authenticatorData,
            fixture.clientDataJson,
            fixture.userSignature.copyOf().apply {
              this[lastIndex] = (this[lastIndex] + 1).toByte()
            },
          ),
      ) shouldBe false
      verify(
        signature =
          serializedPasskey(
            fixture.authenticatorData,
            fixture.clientDataJson,
            fixture.userSignature.copyOf().apply { this[1] = (this[1] + 1).toByte() },
          ),
      ) shouldBe false
      verify(
        signature =
          serializedPasskey(
            fixture.authenticatorData,
            fixture.clientDataJson,
            fixture.userSignature.copyOf().apply { this[33] = (this[33] + 1).toByte() },
          ),
      ) shouldBe false
    }

    "Passkey proof-of-key verification works on JVM and rejects high-S malleable signatures" {
      val curve = CustomNamedCurves.getByName("secp256r1")
      val domain = ECDomainParameters(curve.curve, curve.g, curve.n, curve.h)
      val d = BigInteger("7", 10)
      val pubBytes = curve.g.multiply(d).getEncoded(true)
      val passkeyPubKey = PasskeyPublicKey(pubBytes)

      val authData = authenticatorData(flags = 0x05)
      val msgHash = sha256(authData + sha256(clientData.toByteArray(Charsets.UTF_8)))

      val signer = ECDSASigner()
      signer.init(true, ECPrivateKeyParameters(d, domain))
      val components = signer.generateSignature(msgHash)
      val r = components[0]
      val rawS = components[1]
      val lowS = if (rawS > curve.n.shiftRight(1)) curve.n.subtract(rawS) else rawS
      val highS = curve.n.subtract(lowS)

      fun toFixed32(v: BigInteger): ByteArray {
        val b = v.toByteArray()
        val u = if (b.size == 33 && b[0] == 0.toByte()) b.copyOfRange(1, 33) else b
        return if (u.size == 32) u else ByteArray(32 - u.size) + u
      }

      fun buildPasskeySig(sVal: BigInteger): ByteArray {
        val userSig = byteArrayOf(0x02) + toFixed32(r) + toFixed32(sVal) + pubBytes
        return byteArrayOf(0x06) +
          Bcs.encodeToByteArray(PasskeyAuthenticator(authData, clientData, userSig))
      }

      passkeyPubKey.verifySuiProofOfKey(challenge, buildPasskeySig(lowS)) shouldBe Result.Ok(true)
      passkeyPubKey.verifySuiProofOfKey(challenge, buildPasskeySig(highS)) shouldBe Result.Ok(false)

      val derWithTrailingByte =
        DERSequence(arrayOf(ASN1Integer(r), ASN1Integer(lowS))).encoded + byteArrayOf(0x00)
      shouldThrow<IllegalArgumentException> { normalizeSignature(derWithTrailingByte) }
    }
  })
