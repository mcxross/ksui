package xyz.mcxross.ksui.grpc.unit

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import xyz.mcxross.ksui.core.model.FullNodeConfig
import xyz.mcxross.ksui.core.model.Network
import xyz.mcxross.ksui.core.model.SuiApiType
import xyz.mcxross.ksui.core.model.SuiConfig
import xyz.mcxross.ksui.core.model.SuiSettings
import xyz.mcxross.ksui.grpc.GrpcEndpoint
import xyz.mcxross.ksui.grpc.SuiGrpcClient

class GrpcSuiConfigTest :
  StringSpec({
    "SuiConfig should correctly capture custom gRPC urls and headers" {
      val customSettings =
        SuiSettings(
          network = Network.CUSTOM,
          fullNode = "https://custom-fullnode.com:9443",
          fullNodeConfig =
            FullNodeConfig(headers = mapOf("Authorization" to "Bearer custom-node-api-key")),
        )

      val config = SuiConfig(customSettings)
      val endpoint = GrpcEndpoint.fromUrl(config.getRequestUrl(SuiApiType.FULLNODE))

      config.network shouldBe Network.CUSTOM
      endpoint.host shouldBe "custom-fullnode.com"
      endpoint.port shouldBe 9443
      endpoint.usePlaintext shouldBe false
      config.fullNodeConfig.headers?.get("Authorization") shouldBe "Bearer custom-node-api-key"
    }

    "GrpcEndpoint should default scheme-less urls to tls" {
      val endpoint = GrpcEndpoint.fromUrl("custom-fullnode.com")

      endpoint.host shouldBe "custom-fullnode.com"
      endpoint.port shouldBe 443
      endpoint.usePlaintext shouldBe false
    }

    "GrpcEndpoint should mark http urls as plaintext" {
      val endpoint = GrpcEndpoint.fromUrl("http://custom-fullnode.com")

      endpoint.host shouldBe "custom-fullnode.com"
      endpoint.port shouldBe 80
      endpoint.usePlaintext shouldBe true
    }

    "GrpcEndpoint parses grpc, scheme-relative, user-info, and IPv6 authorities" {
      GrpcEndpoint.fromUrl("grpc://node.example/path") shouldBe
        GrpcEndpoint("node.example", 80, usePlaintext = true)
      GrpcEndpoint.fromUrl("//node.example:7443/query") shouldBe
        GrpcEndpoint("node.example", 7443, usePlaintext = false)
      GrpcEndpoint.fromUrl("https://user@node.example:9443") shouldBe
        GrpcEndpoint("node.example", 9443, usePlaintext = false)
      GrpcEndpoint.fromUrl("https://[::1]:8443") shouldBe
        GrpcEndpoint("::1", 8443, usePlaintext = false)
      GrpcEndpoint.fromUrl("https://[::1]") shouldBe
        GrpcEndpoint("::1", 443, usePlaintext = false)
    }

    "GrpcEndpoint and SuiGrpcClient reject invalid ports and CRLF headers" {
      shouldThrow<IllegalArgumentException> { GrpcEndpoint.fromUrl("https://node.test:0") }
      shouldThrow<IllegalArgumentException> { GrpcEndpoint.fromUrl("https://node.test:70000") }
      shouldThrow<IllegalArgumentException> { GrpcEndpoint.fromUrl("https://node.test:abc") }
      shouldThrow<IllegalArgumentException> {
        SuiGrpcClient.connect(
          "localhost",
          9000,
          usePlaintext = true,
          headers = mapOf("x-api-key" to "bad\r\ninjected: 1"),
        )
      }
      shouldThrow<IllegalArgumentException> {
        SuiGrpcClient.connect(
          "localhost",
          9000,
          usePlaintext = true,
          headers = mapOf("bad header" to "val"),
        )
      }
    }
  })
