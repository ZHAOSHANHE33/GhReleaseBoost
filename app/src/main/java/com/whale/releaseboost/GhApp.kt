package com.whale.releaseboost

import android.app.Application
import com.itos.coui.material3.CouiMaterial3Style
import com.itos.coui.theme.Coui

/** COUI 凝光视效：进程级初始化一次，默认样式跟随宿主 MaterialTheme。 */
class GhApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Coui.initialize(defaultStyle = CouiMaterial3Style())
    }
}
