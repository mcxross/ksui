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
import xyz.mcxross.ksui.client.GraphqlRuntime
import xyz.mcxross.ksui.core.exception.SuiError
import xyz.mcxross.ksui.core.model.AccountAddress
import xyz.mcxross.ksui.core.model.ObjectDataOptions
import xyz.mcxross.ksui.core.model.Result
import xyz.mcxross.ksui.core.model.SuiConfig
import xyz.mcxross.ksui.generated.GetDynamicFieldObjectQuery
import xyz.mcxross.ksui.generated.GetDynamicFieldsQuery
import xyz.mcxross.ksui.generated.GetObjectQuery
import xyz.mcxross.ksui.generated.GetOwnedObjectsQuery
import xyz.mcxross.ksui.generated.MultiGetObjectsQuery
import xyz.mcxross.ksui.generated.TryGetPastObjectQuery
import xyz.mcxross.ksui.generated.type.DynamicFieldName
import xyz.mcxross.ksui.generated.type.ObjectKey

internal suspend fun getObject(
  config: SuiConfig,
  id: String,
  option: ObjectDataOptions,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<GetObjectQuery.Data?, SuiError> = handleQuery {
  runtime
    .client(config)
    .query(
      GetObjectQuery(
        id,
        showBcs = Optional.presentIfNotNull(option.showBcs),
        showOwner = Optional.presentIfNotNull(option.showOwner),
        showPreviousTransaction = Optional.presentIfNotNull(option.showPreviousTransaction),
        showContent = Optional.presentIfNotNull(option.showContent),
        showDisplay = Optional.presentIfNotNull(option.showDisplay),
        showType = Optional.presentIfNotNull(option.showType),
        showStorageRebate = Optional.presentIfNotNull(option.showStorageRebate),
      ),
    )
}
  .toResult()

internal suspend fun getOwnedObjects(
  config: SuiConfig,
  owner: AccountAddress,
  limit: Int?,
  cursor: String?,
  option: ObjectDataOptions,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<GetOwnedObjectsQuery.Data?, SuiError> = handleQuery {
  runtime
    .client(config)
    .query(
      GetOwnedObjectsQuery(
        owner.toString(),
        limit = Optional.presentIfNotNull(limit),
        cursor = Optional.presentIfNotNull(cursor),
        showBcs = Optional.presentIfNotNull(option.showBcs),
        showOwner = Optional.presentIfNotNull(option.showOwner),
        showPreviousTransaction = Optional.presentIfNotNull(option.showPreviousTransaction),
        showContent = Optional.presentIfNotNull(option.showContent),
        showDisplay = Optional.presentIfNotNull(option.showDisplay),
        showType = Optional.presentIfNotNull(option.showType),
        showStorageRebate = Optional.presentIfNotNull(option.showStorageRebate),
      ),
    )
}
  .toResult()

/**
 * Keys per multiGetObjects request. The mainnet and testnet services reject any request larger than
 * `serviceConfig.maxQueryPayloadSize` (5,000 bytes); with this query each key adds about 81 bytes,
 * so 40 keys fit and about 45 do not (measured 2026-11-25). `maxMultiGetSize` (200) is not the
 * binding limit. 32 leaves headroom for longer headers and future fields.
 */
internal const val MULTI_GET_OBJECTS_BATCH_SIZE = 32

// `limit` and `cursor` are accepted for API compatibility only: multiGetObjects takes just `keys`.
internal suspend fun multiGetObjects(
  config: SuiConfig,
  ids: List<String>,
  @Suppress("UNUSED_PARAMETER") limit: Int?,
  @Suppress("UNUSED_PARAMETER") cursor: String?,
  options: ObjectDataOptions,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<MultiGetObjectsQuery.Data?, SuiError> {
  if (ids.size <= MULTI_GET_OBJECTS_BATCH_SIZE) {
    return multiGetObjectsBatch(config, ids, options, runtime)
  }
  val objects = ArrayList<MultiGetObjectsQuery.MultiGetObject?>(ids.size)
  for (batch in ids.chunked(MULTI_GET_OBJECTS_BATCH_SIZE)) {
    when (val result = multiGetObjectsBatch(config, batch, options, runtime)) {
      is Result.Ok -> objects += result.value?.multiGetObjects.orEmpty()
      is Result.Err -> return result
    }
  }
  return Result.Ok(MultiGetObjectsQuery.Data(objects))
}

private suspend fun multiGetObjectsBatch(
  config: SuiConfig,
  ids: List<String>,
  options: ObjectDataOptions,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<MultiGetObjectsQuery.Data?, SuiError> = handleQuery {
  runtime
    .client(config)
    .query(
      MultiGetObjectsQuery(
        ids.map { ObjectKey(it) },
        showBcs = Optional.presentIfNotNull(options.showBcs),
        showOwner = Optional.presentIfNotNull(options.showOwner),
        showPreviousTransaction = Optional.presentIfNotNull(options.showPreviousTransaction),
        showContent = Optional.presentIfNotNull(options.showContent),
        showDisplay = Optional.presentIfNotNull(options.showDisplay),
        showType = Optional.presentIfNotNull(options.showType),
        showStorageRebate = Optional.presentIfNotNull(options.showStorageRebate),
      ),
    )
}
  .toResult()

internal suspend fun tryGetPastObject(
  config: SuiConfig,
  id: String,
  version: Int?,
  option: ObjectDataOptions,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<TryGetPastObjectQuery.Data?, SuiError> = handleQuery {
  runtime
    .client(config)
    .query(
      TryGetPastObjectQuery(
        id,
        version = Optional.presentIfNotNull(version),
        showBcs = Optional.presentIfNotNull(option.showBcs),
        showOwner = Optional.presentIfNotNull(option.showOwner),
        showPreviousTransaction = Optional.presentIfNotNull(option.showPreviousTransaction),
        showContent = Optional.presentIfNotNull(option.showContent),
        showDisplay = Optional.presentIfNotNull(option.showDisplay),
        showType = Optional.presentIfNotNull(option.showType),
        showStorageRebate = Optional.presentIfNotNull(option.showStorageRebate),
      ),
    )
}
  .toResult()

internal suspend fun getDynamicFieldObject(
  config: SuiConfig,
  parentId: String,
  name: DynamicFieldName,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<GetDynamicFieldObjectQuery.Data?, SuiError> = handleQuery {
  runtime.client(config).query(GetDynamicFieldObjectQuery(parentId, name))
}
  .toResult()

internal suspend fun getDynamicFields(
  config: SuiConfig,
  parentId: String,
  first: Int?,
  cursor: String?,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<GetDynamicFieldsQuery.Data?, SuiError> = handleQuery {
  runtime
    .client(config)
    .query(
      GetDynamicFieldsQuery(
        parentId,
        first = Optional.presentIfNotNull(first),
        cursor = Optional.presentIfNotNull(cursor),
      ),
    )
}
  .toResult()
