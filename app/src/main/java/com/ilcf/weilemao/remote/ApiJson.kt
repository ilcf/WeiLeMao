package com.ilcf.weilemao.remote

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/*
 * 网页接口共用的小工具：读请求里的 JSON、回 JSON、回错误。
 * RemoteApi（客户、地址、猫）和 RemoteVisitApi（上门单）都用这一套。
 */

internal val apiJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/** 把请求体按格式读出来；格式不对就回 400 */
internal fun <T> HttpRequest.readJson(serializer: KSerializer<T>): T = try {
    apiJson.decodeFromString(serializer, bodyText())
} catch (e: Exception) {
    throw ApiException(400, "提交的数据格式不对：${e.message}")
}

internal fun <T> okJson(serializer: KSerializer<T>, value: T) =
    HttpResponse.json(apiJson.encodeToString(serializer, value))

internal fun okEmpty() = HttpResponse.json("{}")

internal fun errorJson(status: Int, message: String) =
    HttpResponse.json(apiJson.encodeToString(ErrorDto.serializer(), ErrorDto(message)), status)

internal fun parseId(text: String): Long = text.toLongOrNull() ?: throw ApiException(400, "编号不对：$text")
