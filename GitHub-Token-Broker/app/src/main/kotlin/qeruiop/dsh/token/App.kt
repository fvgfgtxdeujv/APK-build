package qeruiop.dsh.token

import android.app.Application

/** 应用入口：初始化调试日志目录，并按设置同步开关。 */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        DebugLogger.init(this)
        val store = CredentialStore(this)
        DebugLogger.update(store.debugEnabled, store.debugRedact)
    }
}
