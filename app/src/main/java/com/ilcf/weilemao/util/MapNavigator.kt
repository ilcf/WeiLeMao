package com.ilcf.weilemao.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.ilcf.weilemao.data.entity.Address

/** 支持的地图 App（顺序就是弹窗里的顺序） */
enum class MapApp(val label: String, val packageName: String) {
    AMAP("高德地图", "com.autonavi.minimap"),
    BAIDU("百度地图", "com.baidu.BaiduMap"),
    TENCENT("腾讯地图", "com.tencent.map"),
}

/**
 * 唤起第三方地图导航。不接任何地图 SDK，只是用各家公开的 URI 跳过去。
 *
 * - 地址有坐标：直接规划路线到坐标（先转成对应地图的坐标系）。
 * - 没有坐标：用地址文字在地图里搜索，让用户自己点确认，避免搜到同名地点直接开走。
 *
 * 注意：安卓 11 起，App 默认"看不见"别的 App，
 * 必须在 AndroidManifest.xml 的 <queries> 里声明这几个包名，才能检测是否已安装。
 */
object MapNavigator {

    private const val APP_NAME = "喂了猫"
    private const val PACKAGE_NAME = "com.ilcf.weilemao"

    /** 手机上已安装的地图 App */
    fun installedApps(context: Context): List<MapApp> =
        MapApp.entries.filter { isInstalled(context, it.packageName) }

    /** 用指定地图导航，失败返回 false */
    fun navigate(context: Context, app: MapApp, address: Address): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(buildUri(app, address))).apply {
            setPackage(app.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startSafely(context, intent)
    }

    /** 通用 geo: 方式，交给系统里任何能处理地图的 App，失败返回 false */
    fun openWithGeo(context: Context, address: Address): Boolean {
        val lat = address.latitude
        val lng = address.longitude
        val uri = if (lat != null && lng != null) {
            "geo:$lat,$lng?q=$lat,$lng(${Uri.encode(address.fullAddress)})"
        } else {
            "geo:0,0?q=${Uri.encode(address.fullAddress)}"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return startSafely(context, intent)
    }

    private fun buildUri(app: MapApp, address: Address): String {
        val text = Uri.encode(address.fullAddress)
        val lat = address.latitude
        val lng = address.longitude
        val gcj = if (lat != null && lng != null) CoordinateConverter.wgs84ToGcj02(lat, lng) else null

        return when (app) {
            MapApp.AMAP -> if (gcj != null) {
                // dev=0：坐标已经是高德坐标系，不需要高德再偏移
                "amapuri://route/plan/?sourceApplication=${Uri.encode(APP_NAME)}" +
                    "&dlat=${gcj.lat}&dlon=${gcj.lng}&dname=$text&dev=0&t=0"
            } else {
                "androidamap://poi?sourceApplication=${Uri.encode(APP_NAME)}&keywords=$text&dev=0"
            }

            MapApp.BAIDU -> if (gcj != null) {
                val bd = CoordinateConverter.gcj02ToBd09(gcj)
                "baidumap://map/direction?destination=latlng:${bd.lat},${bd.lng}|name:$text" +
                    "&coord_type=bd09ll&mode=driving&src=$PACKAGE_NAME"
            } else {
                "baidumap://map/direction?destination=$text&mode=driving&src=$PACKAGE_NAME"
            }

            MapApp.TENCENT -> if (gcj != null) {
                "qqmap://map/routeplan?type=drive&to=$text&tocoord=${gcj.lat},${gcj.lng}&referer=$PACKAGE_NAME"
            } else {
                "qqmap://map/search?keyword=$text&referer=$PACKAGE_NAME"
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun isInstalled(context: Context, packageName: String): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            context.packageManager.getPackageInfo(packageName, 0)
        }
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    private fun startSafely(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }
}
