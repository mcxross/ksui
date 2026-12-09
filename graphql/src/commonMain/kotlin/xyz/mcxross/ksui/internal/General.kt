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

package xyz.mcxross.ksui.internal

import com.apollographql.apollo.api.Optional
import kotlinx.coroutines.flow.Flow
import xyz.mcxross.ksui.client.GraphqlRuntime
import xyz.mcxross.ksui.core.exception.SuiError
import xyz.mcxross.ksui.core.model.CheckpointId
import xyz.mcxross.ksui.core.model.RawQuery
import xyz.mcxross.ksui.core.model.Result
import xyz.mcxross.ksui.core.model.SuiConfig
import xyz.mcxross.ksui.generated.GetChainIdentifierQuery
import xyz.mcxross.ksui.generated.GetCheckpointQuery
import xyz.mcxross.ksui.generated.GetCheckpointsQuery
import xyz.mcxross.ksui.generated.GetCurrentEpochQuery
import xyz.mcxross.ksui.generated.GetLatestCheckpointSequenceNumberQuery
import xyz.mcxross.ksui.generated.GetLatestSuiSystemStateQuery
import xyz.mcxross.ksui.generated.GetProtocolConfigQuery
import xyz.mcxross.ksui.generated.GetReferenceGasPriceQuery
import xyz.mcxross.ksui.generated.PaginateCheckpointTransactionBlocksQuery
import xyz.mcxross.ksui.generated.PaginateEpochValidatorsQuery
import xyz.mcxross.ksui.generated.SubscribeCheckpointsSubscription

suspend inline fun <reified T> query(config: SuiConfig, query: RawQuery) {}

internal suspend fun getChainIdentifier(
  config: SuiConfig,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<GetChainIdentifierQuery.Data?, SuiError> = handleQuery {
  runtime.client(config).query(GetChainIdentifierQuery())
}
  .toResult()

internal suspend fun getReferenceGasPrice(
  config: SuiConfig,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<GetReferenceGasPriceQuery.Data?, SuiError> = handleQuery {
  runtime.client(config).query(GetReferenceGasPriceQuery())
}
  .toResult()

internal suspend fun getCurrentEpoch(
  config: SuiConfig,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<GetCurrentEpochQuery.Data?, SuiError> = handleQuery {
  runtime.client(config).query(GetCurrentEpochQuery())
}
  .toResult()

internal suspend fun getLatestCheckpointSequenceNumber(
  config: SuiConfig,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<GetLatestCheckpointSequenceNumberQuery.Data?, SuiError> = handleQuery {
  runtime.client(config).query(GetLatestCheckpointSequenceNumberQuery())
}
  .toResult()

internal suspend fun getCheckpoint(
  config: SuiConfig,
  id: CheckpointId?,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<GetCheckpointQuery.Data?, SuiError> = handleQuery {
  runtime.client(config).query(GetCheckpointQuery(Optional.presentIfNotNull(id?.sequenceNumber)))
}
  .toResult()

internal suspend fun getCheckpoints(
  config: SuiConfig,
  first: Int?,
  before: String?,
  last: Int?,
  after: String?,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<GetCheckpointsQuery.Data?, SuiError> = handleQuery {
  runtime
    .client(config)
    .query(
      GetCheckpointsQuery(
        first = Optional.presentIfNotNull(first),
        before = Optional.presentIfNotNull(before),
        last = Optional.presentIfNotNull(last),
        after = Optional.presentIfNotNull(after),
      ),
    )
}
  .toResult()

internal suspend fun getLatestSuiSystemState(
  config: SuiConfig,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<GetLatestSuiSystemStateQuery.Data?, SuiError> = handleQuery {
  runtime.client(config).query(GetLatestSuiSystemStateQuery())
}
  .toResult()

internal suspend fun getProtocolConfig(
  config: SuiConfig,
  protocolVersion: Int?,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<GetProtocolConfigQuery.Data?, SuiError> = handleQuery {
  runtime
    .client(config)
    .query(GetProtocolConfigQuery(protocolVersion = Optional.presentIfNotNull(protocolVersion)))
}
  .toResult()

internal suspend fun paginateCheckpointTransactionBlocks(
  config: SuiConfig,
  id: CheckpointId?,
  after: String?,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<PaginateCheckpointTransactionBlocksQuery.Data?, SuiError> = handleQuery {
  runtime
    .client(config)
    .query(
      PaginateCheckpointTransactionBlocksQuery(
        sequenceNumber = Optional.presentIfNotNull(id?.toGenerated()),
        Optional.presentIfNotNull(after),
      ),
    )
}
  .toResult()

internal suspend fun paginateEpochValidators(
  config: SuiConfig,
  id: Long,
  after: String?,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<PaginateEpochValidatorsQuery.Data?, SuiError> = handleQuery {
  runtime
    .client(config)
    .query(PaginateEpochValidatorsQuery(id, after = Optional.presentIfNotNull(after)))
}
  .toResult()

internal fun subscribeCheckpoints(
  config: SuiConfig,
  after: String?,
  afterCheckpoint: String?,
): Flow<Result<SubscribeCheckpointsSubscription.Data?, SuiError>> =
  subscriptionResults(
    config,
    SubscribeCheckpointsSubscription(
      after = Optional.presentIfNotNull(after),
      afterCheckpoint = Optional.presentIfNotNull(afterCheckpoint),
    ),
  )
