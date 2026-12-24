package com.dsh.giteelite

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dsh.giteelite.core.ui.GiteeLiteTheme
import com.dsh.giteelite.feature.auth.LoginScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 基础 Compose UI 冒烟测试：登录页展示品牌与令牌入口。 */
@RunWith(AndroidJUnit4::class)
class SmokeUiTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun loginScreenShowsBrandingAndTokenEntry() {
        val app = ApplicationProvider.getApplicationContext<GiteeLiteApp>()
        val vm = AppViewModel(app)
        rule.setContent {
            GiteeLiteTheme(vm.settings.value) {
                LoginScreen(vm)
            }
        }
        rule.onNodeWithText("Gitee 轻览").assertExists()
        rule.onNodeWithText("使用私人令牌登录").assertExists()
        rule.onNodeWithText("使用私人令牌登录").assertIsDisplayed()
    }
}
