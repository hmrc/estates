/*
 * Copyright 2026 HM Revenue & Customs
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

package connectors

import com.google.inject.ImplementedBy
import config.AppConfig
import models.{TaxEnrolmentSubscriberResponse, TaxEnrolmentSubscription}
import play.api.libs.json.Json
import play.api.libs.ws.JsonBodyWritables.writeableOf_JsValue
import uk.gov.hmrc.http.client.HttpClientV2
import uk.gov.hmrc.http.{HeaderCarrier, StringContextOps}

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class TaxEnrolmentConnectorImpl @Inject() (http: HttpClientV2, config: AppConfig)(using ec: ExecutionContext)
    extends TaxEnrolmentConnector {

  override def enrolSubscriber(
    subscriptionId: String
  )(using hc: HeaderCarrier): Future[TaxEnrolmentSubscriberResponse] = {
    val taxEnrolmentsEndpoint =
      s"${config.taxEnrolmentsBaseUrl}/tax-enrolments/subscriptions/$subscriptionId/subscriber"

    val taxEnrolmentSubscriptionRequest = TaxEnrolmentSubscription(
      serviceName = "HMRC-TERS-ORG",
      callback = config.taxEnrolmentsPayloadBodyCallback,
      etmpId = subscriptionId
    )

    val url      = taxEnrolmentsEndpoint
    val jsonBody = Json.toJson(taxEnrolmentSubscriptionRequest)

    http
      .put(url"$url")
      .withBody(jsonBody)
      .execute[TaxEnrolmentSubscriberResponse]

  }

}

@ImplementedBy(classOf[TaxEnrolmentConnectorImpl])
trait TaxEnrolmentConnector {
  def enrolSubscriber(subscriptionId: String)(using hc: HeaderCarrier): Future[TaxEnrolmentSubscriberResponse]
}
