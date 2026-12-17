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

import cats.implicits.catsSyntaxEq
import config.AppConfig
import models.ExistingCheckResponse.{
  AlreadyRegistered, BadRequest, Matched, NotMatched, ServerError, ServiceUnavailable
}
import models.*
import models.getEstate.*
import models.variation.VariationResponse.failure
import models.variation.{HipSuccessVariationTrnResponse, VariationResponse}
import play.api.Logging
import play.api.http.Status.*
import play.api.libs.json.*
import play.api.libs.ws.writeableOf_JsValue
import uk.gov.hmrc.http.client.HttpClientV2
import uk.gov.hmrc.http.{HeaderCarrier, HttpReads, HttpResponse, StringContextOps}
import utils.ErrorResponses.{
  DuplicateSubmissionErrorResponse, InternalServerErrorErrorResponse, InvalidRequestErrorResponse,
  ServiceUnavailableErrorResponse
}

import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.UUID
import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}
import scala.util.Try

class HipEstatesConnector @Inject() (http: HttpClientV2, config: AppConfig)(using ec: ExecutionContext)
    extends Logging with EstatesConnector {

  private lazy val estatesServiceUrl: String = s"${config.hipRegistrationBaseUrl}/etmp/RESTAdapter/trustsandestates"

  private lazy val matchEstatesEndpoint: String = s"$estatesServiceUrl/match"

  private lazy val estateRegistrationEndpoint: String = s"$estatesServiceUrl/registration"

  private lazy val getEstateUrl: String = s"${config.hipGetEstateBaseUrl}/etmp/RESTAdapter/trustsandestates"

  private def create5MLDEstateEndpointForUtr(utr: String): String = s"$getEstateUrl/registration/UTR/$utr"

  private lazy val estateVariationsEndpoint: String =
    s"${config.hipVaryEstateBaseUrl}/etmp/RESTAdapter/trustsandestates/registration"

  protected def hipHeaders: Seq[(String, String)] =
    Seq(
      "correlationid"         -> UUID.randomUUID().toString,
      "X-Originating-System"  -> "TRS",
      "X-Receipt-Date"        -> DateTimeFormatter.ISO_INSTANT.format(Instant.now().truncatedTo(ChronoUnit.SECONDS)),
      "X-Transmitting-System" -> "HIP",
      "Authorization"         -> s"Basic ${config.hipAuthorizationToken}"
    )

  def standardErrorLoggerMessage(response: HttpResponse, apiCalled: String) =
    logger.error(s"[$apiCalled] error status ${response.status}) returned from HIP with body: ${response.body}")

  override def checkExistingEstate(existingEstateCheckRequest: ExistingCheckRequest): Future[ExistingCheckResponse] = {

    given hc: HeaderCarrier                                   = HeaderCarrier(extraHeaders = hipHeaders)
    given hipCustomErrResponse: OFormat[HipCustomErrResponse] = HipCustomErrResponse.formats

    val httpReads: HttpReads[ExistingCheckResponse] =
      new HttpReads[ExistingCheckResponse] {
        override def read(method: String, url: String, response: HttpResponse): ExistingCheckResponse =
          response.status match {
            case CREATED                                            =>
              Matched
            case UNPROCESSABLE_ENTITY                               =>
              val code = response.json.as[HipCustomErrResponse].error.errorId
              logger.warn(s"Unprocessable Entity(${response.status}) returned from HIP with body: ${response.body}")
              if (code === "001")
                NotMatched
              else if (code === "002")
                AlreadyRegistered
              else if (code === "999")
                ServerError
              else
                BadRequest
            case BAD_REQUEST | NOT_FOUND | UNAUTHORIZED | FORBIDDEN =>
              standardErrorLoggerMessage(response, "ExistingCheckResponse")
              BadRequest
            case INTERNAL_SERVER_ERROR                              =>
              standardErrorLoggerMessage(response, "ExistingCheckResponse")
              ServerError
            case _                                                  =>
              standardErrorLoggerMessage(response, "ExistingCheckResponse")
              ServiceUnavailable
          }
      }

    logger.info(
      s"[checkExistingEstate] matching estate for correlationid: ${hipHeaders.toMap.getOrElse("correlationid", "NOT FOUND")}"
    )
    val url = matchEstatesEndpoint
    http
      .post(url"$url")
      .withBody(Json.toJson(existingEstateCheckRequest))
      .execute[ExistingCheckResponse](using httpReads, ec)
  }

  override def registerEstate(registration: EstateRegistration): Future[RegistrationResponse] = {

    given hc: HeaderCarrier                                   = HeaderCarrier(extraHeaders = hipHeaders)
    given hipCustomErrResponse: OFormat[HipCustomErrResponse] = HipCustomErrResponse.formats

    val httpReads: HttpReads[RegistrationResponse] =
      (_: String, _: String, response: HttpResponse) =>
        response.status match {
          case CREATED                                =>
            response.json.as[HipSuccessRegistrationTrnResponse].success
          case UNPROCESSABLE_ENTITY                   =>
            val code = response.json.as[HipCustomErrResponse].error.errorId
            logger.warn(s"Unprocessable Entity(${response.status}) returned from HIP with body: ${response.body}")

            if (code === "001") {
              NoMatchResponse
            } else if (code === "002") {
              AlreadyRegisteredResponse
            } else if (code === "999") {
              RegistrationFailureResponse(INTERNAL_SERVER_ERROR)
            } else {
              RegistrationFailureResponse(UNPROCESSABLE_ENTITY)
            }
          case BAD_REQUEST | NOT_FOUND | UNAUTHORIZED =>
            standardErrorLoggerMessage(response, "RegistrationResponse")
            RegistrationFailureResponse(BAD_REQUEST)
          case INTERNAL_SERVER_ERROR | FORBIDDEN      =>
            standardErrorLoggerMessage(response, "RegistrationResponse")
            RegistrationFailureResponse(INTERNAL_SERVER_ERROR)
          case _                                      =>
            standardErrorLoggerMessage(response, "RegistrationResponse")
            RegistrationFailureResponse(SERVICE_UNAVAILABLE)
        }

    logger.info(
      s"[registerEstate] registering estate for correlationid: ${hipHeaders.toMap.getOrElse("correlationid", "NOT FOUND")}"
    )

    http
      .post(url"$estateRegistrationEndpoint")
      .withBody(Json.toJson(registration)(using EstateRegistration.estateRegistrationWriteToDes))
      .execute[RegistrationResponse](using httpReads, ec)
  }

  override def getEstateInfo(utr: String): Future[GetEstateResponse] = {

    given hc: HeaderCarrier = HeaderCarrier(extraHeaders = hipHeaders)

    logger.info(
      s"[getEstateInfo][UTR: $utr] getting playback for estate for correlationId: " +
        s"${hipHeaders.toMap.getOrElse("correlationid", "not found")}"
    )

    def httpReads(utr: String): HttpReads[GetEstateResponse] = (_: String, _: String, response: HttpResponse) =>
      response.status match {
        case OK                                                            =>
          response.json.validate[HipSuccessGetEstateResponseWrapper] match {
            case JsSuccess(estateFound, _) => estateFound.success
            case JsError(errors)           =>
              logger.error(s"[UTR: $utr] Cannot parse as EstateFoundResponse due to ${JsError.toJson(errors)}")
              NotEnoughDataResponse(response.json, JsError.toJson(errors))
          }
        case BAD_REQUEST                                                   =>
          logger.error(
            s"[UTR: $utr]" +
              s" bad request returned from hip: ${response.body}"
          )
          BadRequestResponse
        case UNPROCESSABLE_ENTITY if jsonErrorIdIsEqualTo(response, "000") =>
          notFoundResponse(response, utr)
        case NOT_FOUND                                                     =>
          notFoundResponse(response, utr)
        case SERVICE_UNAVAILABLE                                           =>
          logger.error(
            s"[UTR: $utr]" +
              s" service is unavailable, unable to get trust from hip: ${response.body}"
          )
          ServiceUnavailableResponse
        case status                                                        =>
          logger.error(
            s"[UTR: $utr]" +
              s" error occurred when getting trust, status: $status" +
              s"  and with response body: ${response.body}"
          )
          InternalServerErrorResponse
      }

    def jsonErrorIdIsEqualTo(response: HttpResponse, errorId: String): Boolean =
      Try(response.json \ "error" \ "errorId").toOption
        .flatMap(_.asOpt[String])
        .contains(errorId)

    def notFoundResponse(response: HttpResponse, utr: String) = {
      logger.warn(
        s"[UTR: $utr]" +
          s" trust not found in ETMP for given identifier" +
          s" with response code from HIP: ${response.status}" +
          s" and response body from HIP: ${response.body}"
      )
      ResourceNotFoundResponse
    }

    val url = create5MLDEstateEndpointForUtr(utr)

    http
      .get(url"$url")
      .execute(using httpReads(utr), ec)
  }

  override def estateVariation(estateVariations: JsValue): Future[VariationResponse] = {

    given hc: HeaderCarrier = HeaderCarrier(extraHeaders = hipHeaders)

    logger.info(
      s"[estateVariation] submitting estate variation for correlationid: ${hipHeaders.toMap.getOrElse("correlationid", "NOT FOUND")}"
    )

    val url                                     = estateVariationsEndpoint
    val httpReads: HttpReads[VariationResponse] = new HttpReads[VariationResponse] {
      override def read(method: String, url: String, response: HttpResponse): VariationResponse =
        response.status match {
          case OK                    =>
            val hip = response.json.as[HipSuccessVariationTrnResponse]
            hip.success
          case BAD_REQUEST           =>
            standardErrorLoggerMessage(response, "VariationResponse")
            failure(InvalidRequestErrorResponse)
          case UNPROCESSABLE_ENTITY  =>
            val code = response.json.as[HipCustomErrResponse].error.errorId
            standardErrorLoggerMessage(response, "VariationResponse")
            if (code === "004") {
              failure(DuplicateSubmissionErrorResponse)
            } else if (code === "003") {
              failure(InvalidRequestErrorResponse)
            } else if (code === "999") {
              failure(InternalServerErrorErrorResponse)
            } else
              failure(InvalidRequestErrorResponse)
          case INTERNAL_SERVER_ERROR =>
            standardErrorLoggerMessage(response, "VariationResponse")
            failure(InternalServerErrorErrorResponse)
          case SERVICE_UNAVAILABLE   =>
            standardErrorLoggerMessage(response, "VariationResponse")
            failure(ServiceUnavailableErrorResponse)
          case status                =>
            standardErrorLoggerMessage(response, "VariationResponse")
            failure(ErrorResponse(status.toString, s"Error response from DES: $status"))
        }
    }

    http
      .put(url"$url")
      .withBody(Json.toJson(estateVariations))
      .execute[VariationResponse](using httpReads, ec)
  }

}
