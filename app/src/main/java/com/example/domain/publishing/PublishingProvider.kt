package com.example.domain.publishing

import com.example.domain.model.PlatformType
import com.example.domain.model.PublishErrorType
import com.example.domain.model.PublishRequest
import com.example.domain.model.PublishResult
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

interface PublishingProvider {
    val platform: PlatformType
    suspend fun publish(request: PublishRequest): PublishResult
}

object PublishErrorClassifier {
    fun classifyHttpCode(code: Int): PublishErrorType = when (code) {
        401 -> PublishErrorType.AUTHENTICATION_ERROR
        403 -> PublishErrorType.PERMISSION_ERROR
        400, 422 -> PublishErrorType.INVALID_CONTENT
        429 -> PublishErrorType.RATE_LIMIT_ERROR
        in 500..599 -> PublishErrorType.SERVER_ERROR
        else -> PublishErrorType.UNKNOWN_ERROR
    }

    fun classifyThrowable(t: Throwable): PublishErrorType = when (t) {
        is UnknownHostException, is SocketTimeoutException, is IOException -> PublishErrorType.NETWORK_ERROR
        is SecurityException -> PublishErrorType.AUTHENTICATION_ERROR
        is IllegalArgumentException -> PublishErrorType.INVALID_CONTENT
        else -> PublishErrorType.UNKNOWN_ERROR
    }
}
