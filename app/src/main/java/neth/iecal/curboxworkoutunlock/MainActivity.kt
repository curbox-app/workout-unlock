package neth.iecal.curboxworkoutunlock

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import neth.iecal.curboxworkoutunlock.ui.home.HomeScreen
import neth.iecal.curboxworkoutunlock.ui.home.HomeViewModel
import neth.iecal.curboxworkoutunlock.ui.theme.WorkoutUnlockTheme

class MainActivity : ComponentActivity() {
    private val vm: HomeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WorkoutUnlockTheme {
                HomeScreen(vm)
            }
        }
    }
}
