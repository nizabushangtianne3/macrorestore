package dev.niza.macrorestore.action

import android.Manifest
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/** 一次定位：请求 GPS/网络/被动任一可用提供者的更新，拿第一个结果；30 秒拿不到返回 null。 */
object LocationFix {
    sealed class Outcome {
        class Ok(val location: Location) : Outcome()
        class Failed(val message: String) : Outcome()
    }

    suspend fun get(ctx: ActionContext): Outcome {
        if (!ctx.has(Manifest.permission.ACCESS_FINE_LOCATION)) return Outcome.Failed("缺少「位置」权限")
        val manager = ctx.context.getSystemService(android.content.Context.LOCATION_SERVICE) as LocationManager
        val provider = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .firstOrNull { manager.isProviderEnabled(it) } ?: return Outcome.Failed("定位未开启")
        val deferred = CompletableDeferred<Location>()
        val listener = android.location.LocationListener { location -> deferred.complete(location) }
        runCatching { manager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper()) }
            .onFailure { return Outcome.Failed("请求定位失败：${it.message}") }
        val fix = withTimeoutOrNull(30_000) { deferred.await() }
        runCatching { manager.removeUpdates(listener) }
        return fix?.let { Outcome.Ok(it) } ?: Outcome.Failed("30 秒内没有拿到定位（室内或定位未开启）")
    }
}
