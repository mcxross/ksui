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
import xyz.mcxross.ksui.core.model.Result
import xyz.mcxross.ksui.core.model.SuiConfig
import xyz.mcxross.ksui.generated.QueryEventsQuery
import xyz.mcxross.ksui.generated.SubscribeEventsSubscription
import xyz.mcxross.ksui.model.EventFilter

internal suspend fun queryEvents(
  config: SuiConfig,
  filter: EventFilter,
  before: String?,
  after: String?,
  first: Int?,
  last: Int?,
  runtime: GraphqlRuntime = GraphqlRuntime.Default,
): Result<QueryEventsQuery.Data?, SuiError> = handleQuery {
  runtime
    .client(config)
    .query(
      QueryEventsQuery(
        filter = filter.toGenerated(),
        before = Optional.presentIfNotNull(before),
        after = Optional.presentIfNotNull(after),
        first = Optional.presentIfNotNull(first),
        last = Optional.presentIfNotNull(last),
      ),
    )
}
  .toResult()

internal fun subscribeEvents(
  config: SuiConfig,
  filter: EventFilter?,
  after: String?,
): Flow<Result<SubscribeEventsSubscription.Data?, SuiError>> =
  subscriptionResults(
    config,
    SubscribeEventsSubscription(
      filter = Optional.presentIfNotNull(filter?.toGenerated()),
      after = Optional.presentIfNotNull(after),
    ),
  )
