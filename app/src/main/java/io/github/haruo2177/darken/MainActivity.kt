package io.github.haruo2177.darken

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import dagger.hilt.android.AndroidEntryPoint
import io.github.haruo2177.darken.ui.main.MainScreen
import io.github.haruo2177.darken.ui.main.MainViewModel
import io.github.haruo2177.darken.ui.theme.DarkenTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    /** 画面（MainScreen の viewModel()）と同じインスタンス。 */
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // 画面回転などの作り直しや、履歴からの起動では、同じ案内の要求を二度扱わない
        val launchedFromHistory = (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0
        if (savedInstanceState == null && !launchedFromHistory) {
            handleGuideIntent(intent)
        }
        setContent {
            DarkenTheme {
                MainScreen()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleGuideIntent(intent)
    }

    /** 通知バーのボタンからの案内の要求があれば、案内を出す（オン/オフは変えない）。扱ったら extra を消す。 */
    private fun handleGuideIntent(intent: Intent) {
        GuideRequest.fromExtra(intent.getStringExtra(GuideRequest.EXTRA))?.let(viewModel::onGuideRequested)
        intent.removeExtra(GuideRequest.EXTRA)
    }

    companion object {
        /** 通知バーのボタンから、案内を出させてこの画面を開く Intent。 */
        fun createGuideIntent(context: Context, request: GuideRequest): Intent =
            Intent(context, MainActivity::class.java)
                .putExtra(GuideRequest.EXTRA, request.name)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP,
                )
    }
}
