package com.rustor.data.catalog.mappers

import com.rustor.core.common.error.AppException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException

private const val FIRST_SERVER_ERROR = 500
private const val LAST_SERVER_ERROR = 599

@Suppress("TooGenericExceptionCaught")
internal suspend fun <T> mapErrors(block: suspend () -> T): T = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: AppException) {
    throw e
} catch (e: HttpException) {
    throw e.toAppException()
} catch (e: ConnectException) {
    throw AppException.ServiceUnavailable(e)
} catch (e: SocketTimeoutException) {
    throw AppException.Timeout(e)
} catch (e: IOException) {
    throw AppException.NoInternet(e)
} catch (e: SerializationException) {
    throw AppException.Parsing(e)
} catch (e: Exception) {
    throw AppException.Unknown(e)
}

private fun HttpException.toAppException(): AppException = if (code() in FIRST_SERVER_ERROR..LAST_SERVER_ERROR) {
    AppException.ServiceUnavailable(this)
} else {
    AppException.Unknown(this)
}
