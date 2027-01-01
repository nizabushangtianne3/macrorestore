package dev.niza.macrorestore.triggers

import android.content.Context
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

/** 设备管理器策略：系统只给声明了 watch-login 的管理员投递 ACTION_PASSWORD_FAILED，「解锁失败」触发器靠它（扫测抓到漏声明）。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DeviceAdminPolicyTest {
    @Test
    fun deviceAdminDeclaresWatchLogin() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<Context>()
        val parser = context.resources.getXml(dev.niza.macrorestore.R.xml.device_admin)
        val tags = ArrayList<String>()
        while (parser.next() != XmlPullParser.END_DOCUMENT) if (parser.eventType == XmlPullParser.START_TAG) tags += parser.name
        assertTrue("device_admin.xml 缺 <watch-login/>，failed_login 永远收不到 PASSWORD_FAILED；实际：$tags", "watch-login" in tags)
        assertTrue("force-lock" in tags && "disable-camera" in tags)
    }
}
