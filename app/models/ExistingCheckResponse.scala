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

package models

import play.api.http.Status.*
import play.api.libs.json.Format
import uk.gov.hmrc.http.{HttpReads, HttpResponse}
import utils.Constants

sealed trait ExistingCheckResponse

object ExistingCheckResponse {

  case object Matched extends ExistingCheckResponse

  case object NotMatched extends ExistingCheckResponse

  case object BadRequest extends ExistingCheckResponse

  case object AlreadyRegistered extends ExistingCheckResponse

  case object ServerError extends ExistingCheckResponse

  case object ServiceUnavailable extends ExistingCheckResponse

  given desResponseReads: Format[DesResponse]           = DesResponse.formats
  given desErrorResponseReads: Format[DesErrorResponse] = DesErrorResponse.formats

  given httpReads: HttpReads[ExistingCheckResponse] =
    new HttpReads[ExistingCheckResponse] {
      override def read(method: String, url: String, response: HttpResponse): ExistingCheckResponse =
        response.status match {
          case OK                  =>
            if (response.json.as[DesResponse].`match`) Matched else NotMatched
          case CONFLICT            =>
            if (response.body.contains(Constants.ALREADY_REGISTERED_CODE)) {
              AlreadyRegistered
            } else {
              ServerError
            }
          case BAD_REQUEST         =>
            BadRequest
          case SERVICE_UNAVAILABLE =>
            ServiceUnavailable
          case _                   =>
            ServerError
        }
    }

}
