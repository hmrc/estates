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

import play.api.libs.json.{Json, OFormat}

case class ExistingEstateResponse(`match`: Boolean)

object ExistingEstateResponse {
  given formats: OFormat[ExistingEstateResponse] = Json.format[ExistingEstateResponse]
}

case class HipEstateMatchResponse(success: ExistingEstateResponse)

object HipEstateMatchResponse {
  given formats: OFormat[HipEstateMatchResponse] = Json.format[HipEstateMatchResponse]
}

case class HipErr(code: String, message: String, logID: String)

object HipErr {
  given formats: OFormat[HipErr] = Json.format[HipErr]
}

case class HipErrResponse(error: HipErr)

object HipErrResponse {
  given formats: OFormat[HipErrResponse] = Json.format[HipErrResponse]
}

case class HipCustomErr(processingDate: String, errorId: String, text: String)

object HipCustomErr {
  given formats: OFormat[HipCustomErr] = Json.format[HipCustomErr]
}

case class HipCustomErrResponse(error: HipCustomErr)

object HipCustomErrResponse {
  given formats: OFormat[HipCustomErrResponse] = Json.format[HipCustomErrResponse]
}

case class HipSuccessRegistrationTrnResponse(success: RegistrationTrnResponse)

object HipSuccessRegistrationTrnResponse {
  given formats: OFormat[HipSuccessRegistrationTrnResponse] = Json.format[HipSuccessRegistrationTrnResponse]
}
