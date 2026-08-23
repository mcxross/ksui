/*
 * Copyright 2024 McXross
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package xyz.mcxross.ksui.client

import com.apollographql.apollo.ApolloClient
import io.ktor.client.*
import xyz.mcxross.ksui.core.client.ClientConfig
import xyz.mcxross.ksui.core.model.SuiApiType
import xyz.mcxross.ksui.core.model.SuiConfig

/**
 * Create a new Ktor client with the given configuration.
 *
 * Each client is platform-specific with a different engine. Each engine has its own configuration
 * options.
 */
expect fun httpClient(clientConfig: ClientConfig): HttpClient

fun getClient(clientConfig: ClientConfig) = httpClient(clientConfig)

fun getGraphqlClient(config: SuiConfig): ApolloClient {
  val builder = ApolloClient.Builder().serverUrl(config.getRequestUrl(SuiApiType.INDEXER))
  config.getHeaders(SuiApiType.INDEXER)?.forEach { (key, value) ->
    builder.addHttpHeader(key, value.toString())
  }
  return builder.build()
}

/** Supplies Apollo clients to internal GraphQL operations. */
internal fun interface GraphqlClientProvider {
  fun client(config: SuiConfig): ApolloClient
}

/** Runtime dependencies used by GraphQL operations. */
internal class GraphqlRuntime(
  private val clientProvider: GraphqlClientProvider = GraphqlClientProvider(::getGraphqlClient)
) {
  fun client(config: SuiConfig): ApolloClient = clientProvider.client(config)

  companion object {
    val Default = GraphqlRuntime()
  }
}
